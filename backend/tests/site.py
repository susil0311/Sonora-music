"""Smoke test the actual Go templates with local data and no external media."""
import base64
import os
from playwright.sync_api import sync_playwright, expect

base = os.environ.get('SITE_BASE_URL', 'http://localhost:8272').rstrip('/')
admin_password = os.environ.get('SONORA_ADMIN_PASSWORD', '')
errors = []


def route(request):
    url = request.request.url
    if url.startswith('https://api.github.com/'):
        request.fulfill(json=[dict(tag_name='v1.2.3', assets=[], body='Release notes')])
    elif url.startswith(base + '/') and request.request.resource_type != 'media':
        request.continue_()
    else:
        request.abort()


def assert_distinct_fg_bg(locator, context):
    fg, bg = locator.evaluate("el => { const s = getComputedStyle(el); return [s.color, s.backgroundColor]; }")
    assert fg != bg, f"{context}: text color equals background ({fg})"


with sync_playwright() as playwright:
    browser = playwright.chromium.launch(channel='chrome')
    page = browser.new_page(reduced_motion='reduce', color_scheme='dark')
    page.set_default_timeout(5000)
    # Battery conservation used to freeze the phone entrance near opacity zero.
    page.add_init_script("""Object.defineProperty(navigator, 'getBattery', {
        value: async () => Object.assign(new EventTarget(), {charging:false, level:0.13})
    })""")
    page.on('pageerror', lambda error: errors.append(str(error)))
    page.route('**/*', route)
    for width in (320, 390, 768, 1024, 1440):
        page.emulate_media(reduced_motion='no-preference' if width == 390 else 'reduce')
        page.set_viewport_size({'width': width, 'height': 844})
        for path in ('/', '/listen-together'):
            page.goto(base + path)
            page.evaluate('document.fonts.ready')
            expect(page.locator('h1')).to_have_count(1)
            expect(page.locator('#theme')).to_be_visible()
            for selector in ['header .brand', '#theme', '.menu-toggle', 'h1', '.cells', '.screen-switch', '.whispers-show', '.demo-message']:
                el = page.locator(selector)
                if el.is_visible():
                    rect = el.bounding_box()
                    assert rect['x'] >= -1 and rect['x'] + rect['width'] <= width + 1, (width, path, selector, rect)
            if width <= 1040:
                page.locator('.menu-toggle').click()
                expect(page.locator('#nav-links')).to_be_visible()
                assert_distinct_fg_bg(page.locator('#nav-links .nav-download'), f"{width} {path} dark mobile Download")
                page.keyboard.press('Escape')
                expect(page.locator('#nav-links')).to_be_hidden()
            if path == '/':
                expect(page.locator('.feature-grid article')).to_have_count(9)
                for title in ('Sonora Recognition', 'Nearby rooms', 'Soundprint & Replay', 'Ringtone Studio'):
                    expect(page.locator('.feature-grid').get_by_role('heading', name=title, exact=True)).to_be_visible()
                expect(page.locator('#changelog .development-highlights')).to_have_count(1)
                expect(page.locator('.download-note')).to_contain_text('published stable APKs only')
                expect(page.locator('html.quiet')).to_have_count(1)
                expect(page.locator('.devices')).to_have_css('opacity', '1')
                expect(page.locator('.tour-phone .start-demo')).to_have_count(0)
                expect(page.locator('.tour-phone .sound:visible')).to_have_count(1)
                expect(page.locator('#hero-version')).to_contain_text('v1.2.3')
                page.locator('[data-view=library]').click()
                expect(page.locator('.front img')).to_have_attribute('src', '/assets/site/screen-library.webp')
                page.locator('[data-screen=library]').click()
                shot = page.locator('#tour-screen')
                expect(shot).to_be_visible()
                expect(shot).to_have_css('pointer-events', 'none')
                expect(shot).to_have_attribute('draggable', 'false')
                phone = page.locator('.tour-phone')
                phone.click()
                expect(page.locator('dialog[open], #zoom-screen, #lightbox')).to_have_count(0)
                for event in ('contextmenu', 'dragstart'):
                    assert not phone.evaluate('(el, type) => el.dispatchEvent(new Event(type, {cancelable:true}))', event)
                page.locator('[data-screen=whispers]').click()
                expect(shot).to_be_hidden()
                expect(page.locator('[data-preview=whispers]')).to_be_visible()
            else:
                expect(page.locator('#nearby-guide')).to_contain_text('Nearby invitations must be opened in the app')
            print('Checked', width, path)
    page.goto(base + '/')
    page.locator('.match-demo button').click()
    expect(page.locator('.match-demo output')).to_contain_text('Mun Andhi')
    page.locator('.sample-pass button').click()
    expect(page.locator('.sample-pass output')).to_contain_text('Sample month')
    page.goto(base + '/listen-together')
    page.locator('#theme').click()
    expect(page.locator('html')).to_have_attribute('data-theme', 'light')
    message = page.locator('.demo-message input')
    message.click()
    expect(message).to_be_focused()
    expect(message).to_have_css('outline-style', 'none')
    message.fill('Room example')
    message.press('Enter')
    page.locator('.chat-tabs button').last.click()
    expect(page.locator('.sent-list')).not_to_contain_text('Room example')
    message.click()
    expect(message).to_be_focused()
    expect(message).to_have_css('outline-style', 'none')
    message.fill('Private example')
    message.press('Enter')
    page.locator('.chat-tabs button').first.click()
    expect(page.locator('.sent-list')).to_contain_text('Room example')
    expect(page.locator('.sent-list')).not_to_contain_text('Private example')
    field = page.locator('#room-code')
    field.fill('abc')
    page.locator('form button').click()
    expect(page.locator('#error')).to_contain_text('six-character')
    expect(page.locator('#error')).to_have_css('color', 'rgb(179, 38, 30)')
    # Light-mode mobile header pill and Download button contrast checks across subpages.
    page.set_viewport_size({'width': 390, 'height': 844})
    for sub in ('/status', '/privacy', '/terms'):
        page.goto(base + sub)
        expect(page.locator('html')).to_have_attribute('data-theme', 'light')
        expect(page.locator('footer.site-footer')).to_be_visible()
        header = page.locator('header.site-header').bounding_box()
        theme = page.locator('#theme').bounding_box()
        assert theme['y'] + theme['height'] <= header['y'] + header['height'] + 1, (sub, header, theme)
        page.locator('.menu-toggle').click()
        assert_distinct_fg_bg(page.locator('#nav-links .nav-download'), f"390 {sub} light mobile Download")
        page.keyboard.press('Escape')
    page.set_viewport_size({'width': 1440, 'height': 900})
    room = page.request.post(base + '/api/parties', data=dict(userId='user', deviceId='phone', displayName='Host')).json()
    code = room['code']
    page.goto(base + '/listen-together')
    field.fill(base + '/invite/' + code)
    expect(field).to_have_value(code)
    page.locator('form button').click()
    expect(page.locator('#joinBtn')).to_be_visible()
    page.locator('#invite-qr summary').click()
    expect(page.locator('#invite-qr canvas')).to_be_visible()
    # Invalid invite state renders clean ticket card without joinBtn.
    invalid_res = page.goto(base + '/invite/INVALID')
    assert invalid_res.status == 400
    expect(page.locator('.ticket')).to_be_visible()
    expect(page.locator('#joinBtn')).to_have_count(0)
    page.goto(base + '/status')
    expect(page.locator('#status-title')).to_contain_text('available')
    expect(page.locator('html')).to_have_attribute('data-theme', 'light')
    page.goto(base + '/privacy')
    for detail in ('Song recognition', 'Nearby listening', 'Soundprint, Replay and backup'):
        expect(page.get_by_role('heading', name=detail)).to_be_visible()
    expect(page.locator('html')).to_have_attribute('data-theme', 'light')
    expect(page.locator('#theme')).to_be_visible()
    if len(admin_password) >= 8:
        unauth = page.request.get(base + '/control')
        assert unauth.status == 401
        token = base64.b64encode(f"admin:{admin_password}".encode()).decode()
        auth_page = browser.new_page(extra_http_headers={'Authorization': f'Basic {token}'}, color_scheme='dark')
        auth_page.goto(base + '/control')
        expect(auth_page.locator('h1')).to_contain_text('Control')
        expect(auth_page.locator('[data-metric="parties"]')).not_to_have_text('—')
        auth_page.close()
    assert not errors, errors
    browser.close()
