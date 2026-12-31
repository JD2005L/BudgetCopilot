#!/usr/bin/env python3
"""Reads the CRA's own table of yearly TFSA limits and brings limits/tfsa.txt up to date.

Nothing is guessed: when the page looks different, or a number is not what a limit can be, this stops with
an error and changes nothing. The app checks the same things again before it uses the file (TfsaLimits.kt).
"""
import datetime
import html
import pathlib
import re
import subprocess
import sys

PAGE = "https://www.canada.ca/en/revenue-agency/services/tax/registered-plans-administrators/pspa/mp-rrsp-dpsp-tfsa-limits-ympe.html"
FILE = pathlib.Path(__file__).resolve().parent.parent / "limits" / "tfsa.txt"
HEAD = f"""# What each year adds to everyone's room in a tax-free savings account, in dollars.
# Copied from the CRA's table by .github/workflows/tfsa-limits.yml, never by hand:
# {PAGE}
"""


def from_page(page: str) -> dict[int, int]:
    text = " ".join(html.unescape(re.sub(r"<[^>]+>", " ", page)).split())
    table = re.search(r"Year TFSA dollar limit ALDA dollar limit((?: \d{4} \$[\d,]+ (?:\$[\d,]+|N/A|n/a|-|–|—))+)", text)
    if not table:
        sys.exit("The table wasn't where it used to be. Look at the page and correct this script.")
    return {int(y): int(a.replace(",", "")) for y, a in re.findall(r" (\d{4}) \$([\d,]+) \S+", table[1])}


def from_file(text: str) -> dict[int, int]:
    return {int(y): int(a) for y, a in re.findall(r"^(\d{4})=(\d+)$", text, re.M)}


def check(have: dict[int, int], found: dict[int, int], this_year: int) -> dict[int, int]:
    """The years to add. Stops when a year that is known already says something else."""
    for y in sorted(have.keys() & found.keys()):
        if have[y] != found[y]:
            sys.exit(f"The page says {found[y]} for {y}, and the file {have[y]}. A person has to look at this.")
    new = {y: a for y, a in found.items() if y not in have and y > max(have)}
    for y, a in new.items():
        if y > this_year + 1 or a % 500 or not 5000 <= a <= 15000:
            sys.exit(f"{a} for {y} can't be right. A person has to look at this.")
    if sorted({*have, *new}) != list(range(min(have), max({*have, *new}) + 1)):
        sys.exit("A year is missing. A person has to look at this.")
    return new


def main() -> None:
    today = datetime.date.today()
    text = FILE.read_text()
    have = from_file(text)
    # curl, because the site leaves Python's own reader waiting without an answer.
    page = subprocess.run(["curl", "-fsS", "--proto", "=https", "--retry", "3", "-m", "60", PAGE], check=True, capture_output=True, text=True, timeout=300).stdout
    new = check(have, from_page(page), today.year)
    last = re.search(r"^# Compared with it on (\d{4}-\d\d-\d\d)\.$", text, re.M)
    if not new and last and (today - datetime.date.fromisoformat(last[1])).days < 25:
        print("Nothing new.")
        return
    rows = "".join(f"{y}={a}\n" for y, a in sorted({**have, **new}.items()))
    FILE.write_text(f"{HEAD}# Compared with it on {today}.\n{rows}")
    print(f"Added {new}." if new else "Nothing new. The date was updated.")


if __name__ == "__main__":
    main()
