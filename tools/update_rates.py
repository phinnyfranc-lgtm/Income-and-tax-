"""Reads the Central Bank of Kenya key-rates box and updates data/rates.json.
Fails loudly (and leaves the file untouched) if the page changes or a value looks wrong."""
import html, json, re, sys, urllib.request

PAGE = "https://centralbank.go.ke/statistics/inflation-rates/"
FILE = "data/rates.json"

def to_text(page: str) -> str:
    page = re.sub(r"(?s)<(script|style).*?</\1>", " ", page)
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", page)))

def find(text: str, label: str, date: str, low: float, high: float):
    m = re.search(label + r"\s*([0-9]+(?:\.[0-9]+)?)\s*%\s*(" + date + ")", text)
    if not m:
        sys.exit(f"Could not find '{label}' on the page")
    value = round(float(m.group(1)) / 100, 6)
    if not low <= value <= high:
        sys.exit(f"'{label}' value {value} is outside {low}..{high}")
    return {"value": value, "asOf": m.group(2)}

def extract(page: str) -> dict:
    text = to_text(page)
    return {
        "inflation": find(text, "Inflation Rate", r"[A-Za-z]{3} \d{4}", 0.0, 0.4),
        "tbill91": find(text, "91-Day T-Bill", r"\d{1,2} [A-Za-z]{3} \d{4}", 0.01, 0.3),
    }

def main():
    request = urllib.request.Request(PAGE, headers={"User-Agent": "Mozilla/5.0 (rates updater)"})
    with urllib.request.urlopen(request, timeout=60) as response:
        fresh = extract(response.read().decode("utf-8", "replace"))
    with open(FILE) as f:
        data = json.load(f)
    data.update(fresh)
    with open(FILE, "w") as f:
        json.dump(data, f, indent=2)
        f.write("\n")
    print(fresh)

if __name__ == "__main__":
    main()
