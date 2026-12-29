"""Pokazuje wyniki testów w przebiegu na GitHubie: python summary.py <folder z plikami XML>"""
import os, pathlib, sys, xml.etree.ElementTree as X

rows, bad, count = [], [], 0
for path in sorted(pathlib.Path(sys.argv[1]).glob("*.xml")):
    suite = X.parse(path).getroot()
    wrong = [c for c in suite.iter("testcase") if c.find("failure") is not None or c.find("error") is not None]
    count += int(suite.get("tests"))
    bad += wrong
    rows.append(f"| {suite.get('name')} | {suite.get('tests')} | {len(wrong)} | {float(suite.get('time')):.1f} s |")
for case in bad:
    why = case.find("failure") if case.find("failure") is not None else case.find("error")
    text = (why.get("message") or why.text or "").strip()[:600].replace("%", "%25").replace("\n", "%0A")
    print(f"::error title={case.get('classname')}.{case.get('name')}::{text}")
print(f"::{'error' if bad or not count else 'notice'} title=Testy::zaliczone {count - len(bad)} z {count}")
if "GITHUB_STEP_SUMMARY" in os.environ:
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as out:
        out.write("\n".join([f"### Testy: zaliczone {count - len(bad)} z {count}", "", "| Zestaw | Testy | Błędy | Czas |", "|---|---|---|---|", *rows, ""]))
# Brak wyników też jest błędem, bo znaczy, że nic się nie sprawdziło.
sys.exit(1 if bad or not count else 0)
