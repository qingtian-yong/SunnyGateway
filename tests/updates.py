"""Exercise the Android assets with a simulated native bridge in headless Chromium."""
from pathlib import Path
from shutil import which

from playwright.sync_api import sync_playwright

ASSETS = Path(__file__).resolve().parents[1] / "Android/app/src/main/assets"


def check_dialogs(page):
    page.set_default_timeout(10000)
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.add_init_script("""
        window.actions = [];
        window.Aurum = {action: (name, value) => actions.push([name, value])};
    """)
    page.route("https://sunny.test/*", lambda route: route.fulfill(path=ASSETS / route.request.url.split("/")[-1]))
    page.goto("https://sunny.test/index.html")

    def send(event, **data):
        page.evaluate("([name,data]) => receive(name,data)", [event, data])

    def state(**extra):
        defaults = dict(version="1.5", phase="off", elapsed=0, autoUpdates=True)
        send("state", **{**defaults, **extra})

    def last_action():
        return page.evaluate("actions.at(-1)")

    dialog = page.get_by_role("dialog")
    state(showChanges=True, updateDue=True)
    assert "4N" in dialog.inner_text() and last_action() == ["changesSeen", ""]
    dialog.get_by_text("知道了").click()
    state(showChanges=True, updateDue=True)
    assert not dialog.is_visible() and last_action() == ["checkUpdate", "auto"]

    # Results arriving during another operation must wait until the home page is clear.
    page.evaluate("direct('gpt')")
    dialog.locator('input').first.fill("test-model")
    send("update", automatic=True, latest="1.6")
    assert dialog.locator("input").first.input_value() == "test-model"
    page.evaluate("backPage(); tab('studio')")
    state()
    assert not dialog.is_visible()
    page.evaluate("tab('home')")
    state()
    assert "发现新版本 v1.6" in dialog.inner_text()
    dialog.get_by_role("button", name="下载 APK · v1.6").click()
    assert last_action() == ["downloadUpdate", ""]
    dialog.get_by_text("跳过此版本").click()
    assert last_action() == ["skipUpdate", ""]
    send("update", automatic=True, latest="1.6", skipped=True)
    assert not dialog.is_visible()
    send("updateFailed")
    send("update", automatic=True, latest="")
    assert not dialog.is_visible()

    page.locator('[data-tab="settings"]').click()
    toggle = page.locator('[data-do="autoUpdates"]')
    toggle.click()
    assert last_action() == ["autoUpdates", "off"]
    state(autoUpdates=False)
    assert toggle.get_attribute("aria-checked") == "false"
    page.locator('[data-do="checkUpdate"]').click()
    assert last_action() == ["checkUpdate", ""]
    send("updateFailed")
    dialog.get_by_text("重新检查").click()
    send("update", automatic=False, latest="1.6", skipped=True)
    assert "发现新版本 v1.6" in dialog.inner_text()
    dialog.get_by_text("稍后再说").click()
    page.locator('[data-tab="home"]').click()
    state(autoUpdates=False)
    send("update", automatic=True, latest="1.7")
    assert not dialog.is_visible()
    state()
    send("update", automatic=True, latest="1.7")
    assert "发现新版本 v1.7" in dialog.inner_text()
    assert not errors, errors


if __name__ == "__main__":
    with sync_playwright() as runner:
        browser = runner.chromium.launch(executable_path=which("chromium"))
        check_dialogs(browser.new_page(viewport={"width": 360, "height": 740}))
        browser.close()
        print("Update dialog checks passed.")
