"""Exercise the standalone report or the deployed demo in Chrome with Playwright."""
import json
import sys
import tempfile
import zipfile
from pathlib import Path

from playwright.sync_api import sync_playwright


def check(browser, url, width, language):
    page = browser.new_page(viewport={"width": width, "height": 940}, locale=language)
    page.set_default_timeout(5000)
    errors, requests = [], []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.on("request", lambda request: requests.append(request.url))
    page.goto(url, timeout=35000)
    data = json.loads(page.text_content("#dataset"))
    if data["demo"]:
        page.wait_for_selector("#starter")
        assert page.locator("mark").all_text_contents() == ["3", "2"]
        for i, end, diff in [(0, "9007199254740992", []), (2, "9223372036854775807", ["7", "8"])]:
            page.click(f'[data-id="{i}"]')
            assert page.locator("mark").all_text_contents() == diff
            assert end in page.inner_text(".snippet pre")
            assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
            assert page.eval_on_selector_all(".capture-row code", "els => els.every(e => e.offsetHeight < 40)")
        page.click('[data-format="Maven"]')
        assert "<version>0.8.1</version>" in page.inner_text(".snippet pre")
        page.click('[data-format="Gradle"]')
        assert "io.github.algorithm-zh:toolcallcheck:0.8.1" in page.inner_text(".snippet pre")
        with page.expect_download() as event:
            page.click("#starter")
        with zipfile.ZipFile(event.value.path()) as archive:
            for path in ("pom.xml", "README.md", "src/test/java/example/OrderIdTest.java",
                         "src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker"):
                assert archive.read(path).decode() == (Path(__file__).parent / "starter" / path).read_text(encoding="utf8")
            assert len(archive.namelist()) == 5 and "LICENSE" in archive.namelist()
        page.click("#inspect")
        assert "9223372036854775807" in page.inner_text(".payload pre")
        page.click('nav a[href="#start"]')
        page.click('[data-id="1"]')
        page.click("#inspect")
    else:
        assert "starter" not in data
        assert page.locator('nav a[href="#start"]').count() == 0
        page.locator(".items button").filter(has_text="track").click()
    page.wait_for_selector(".toolname")
    assert page.locator(".toolname h2").inner_text() == "track"
    assert page.locator(".field code").all_text_contents() == ["9007199254740993", "9007199254740992"]
    assert page.locator("mark").all_text_contents() == ["3", "2"]
    assert page.locator(".strip button").count() == 48
    assert page.locator(".items button").count() == 6
    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
    page.click("#next")
    assert "-9007199254740993" in page.inner_text(".payload pre")
    page.click("#prev")
    page.click("#filter")
    assert page.locator(".items button").count() == 5
    page.click("#filter")
    results = page.evaluate("""() => [...document.querySelectorAll('.strip button')].map(b => {
        b.click()
        return [document.querySelector('.toolname h2').textContent,
                document.querySelector('.payload pre').textContent]
    })""")
    expected = [[tool, call["input"]] for tool, row in data["report"]["traces"].items() for call in row["calls"]]
    assert sorted(results) == sorted(expected)
    page.locator(".items button").first.click()
    page.locator("summary").first.click()
    assert page.locator(".schema").is_visible()
    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
    page.locator("nav a").last.click()
    page.wait_for_selector(".repo")
    assert page.locator(".repo").count() == 19
    assert page.locator(".flag").count() == 5
    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
    page.fill("#query", "mateclaw")
    assert page.locator(".repo").count() == 1
    page.select_option("#sort", "parameters")
    assert page.inner_text(".repo b") == "418"
    page.click("#lang")
    page.click('nav a[href="#diff"]')
    page.wait_for_selector("#save")
    with tempfile.TemporaryDirectory() as tmp:
        file = Path(tmp) / "diff.json"
        with page.expect_download() as event:
            page.click("#save")
        event.value.save_as(str(file))
        value = json.loads(file.read_text(encoding="utf8"))
        assert value == data["report"]
        file.write_text("{}", encoding="utf8")
        page.set_input_files("#file", str(file))
        page.wait_for_selector("#toast")
        assert "diff.json" in page.inner_text("#toast")
        hostile = "</script><img src=x onerror=alert(1)>"
        for trace in value["traces"].values():
            trace["before"] = hostile
        file.write_text(json.dumps(value), encoding="utf8")
        page.set_input_files("#file", str(file))
        page.wait_for_selector("#reset")
        if data["demo"]:
            page.click('nav a[href="#start"]')
            page.click("#inspect")
            page.wait_for_selector("#reset")
        page.locator("summary").first.click()
        assert hostile in page.inner_text(".schema")
        assert page.locator("img").count() == 0
        page.click("#reset")
    assert not errors, errors
    assert all(u == url or u.startswith("data:") for u in requests), requests
    page.close()
    print(width, language, "48 inputs, 19 repositories, import and export OK")


if __name__ == "__main__":
    url = sys.argv[1] if len(sys.argv) > 1 else Path("target/viewer.html").resolve().as_uri()
    with sync_playwright() as playwright:
        chrome = playwright.chromium.launch(channel="chrome", headless=False, args=["--headless=new"])
        for size, lang in ((1400, "zh-CN"), (840, "en-US"), (390, "zh-CN"), (360, "en-US")):
            check(chrome, url, size, lang)
        chrome.close()
