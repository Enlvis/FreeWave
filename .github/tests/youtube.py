"""Sprawdza, jak oficjalny odtwarzacz YouTube reaguje na stronę z aplikacji, zależnie od adresu, którym się przedstawia."""
import re, time
from playwright.sync_api import sync_playwright

text = open("src/commonMain/kotlin/Tube.kt", encoding="utf-8").read()
html = re.search(r'fun page\(site:String\)="""(.*?)"""', text, re.S).group(1)
phone = "Mozilla/5.0 (Linux; Android 14; Pixel 6; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36"
with sync_playwright() as play:
    chrome = play.chromium.launch(channel="chrome", args=["--autoplay-policy=no-user-gesture-required"])
    for site in ("https://app.freewave.music", "https://enlvis.github.io"):
        for agent in (None, phone):
            for film in ("M7lc1UVf-VE", "aqz-KE-bpKQ"):
                context = chrome.new_context(user_agent=agent) if agent else chrome.new_context()
                page = context.new_page()
                sent = []
                page.on("request", lambda r: "/embed" in r.url and sent.append(r.headers.get("referer", "brak")))
                page.route(site + "/", lambda route: route.fulfill(content_type="text/html", body=html.replace("$site", site)))
                page.goto(site + "/")
                page.evaluate(f"go('{film}',1)")
                time.sleep(14)
                said = ""
                for f in page.frames[1:]:
                    try: said += " " + f.evaluate("document.body?document.body.innerText:''")
                    except Exception: pass
                print(f"::notice::{site} {'telefon' if agent else 'komputer'} {film}: {page.evaluate('look()')} referer {sent[:2]} napis: {' '.join(said.split())[:220]}", flush=True)
                context.close()
