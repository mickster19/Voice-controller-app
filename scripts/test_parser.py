import json
from pathlib import Path

COMMANDS_FILE = Path(__file__).resolve().parent.parent / "commands" / "commands_en_sw.json"

with open(COMMANDS_FILE, "r", encoding="utf-8") as f:
    COMMANDS = json.load(f)

def parse_command(text: str) -> dict:
    cleaned = " ".join(text.lower().strip().split())
    if not cleaned:
        return {"action": "unknown", "target": None, "raw": text}

    # Check open_app prefixes (longest match first)
    open_prefixes = COMMANDS.get("open_app", {}).get("en", []) + COMMANDS.get("open_app", {}).get("sw", [])
    for prefix in sorted(open_prefixes, key=len, reverse=True):
        if cleaned == prefix:
            return {"action": "open_app", "target": None, "raw": text}
        if cleaned.startswith(prefix + " "):
            target = cleaned[len(prefix) + 1:].strip()
            return {"action": "open_app", "target": target or None, "raw": text}

    # Check other actions (longest phrase match first)
    matches = []
    for action, langs in COMMANDS.items():
        if action == "open_app":
            continue
        for phrases in langs.values():
            for phrase in phrases:
                if phrase in cleaned:
                    matches.append((len(phrase), action, phrase))

    if matches:
        matches.sort(reverse=True)
        _, action, matched_phrase = matches[0]
        return {"action": action, "target": matched_phrase, "raw": text}

    return {"action": "unknown", "target": None, "raw": text}

if __name__ == "__main__":
    samples = [
        "open TikTok",
        "Fungua efootball",
        "shusha",
        "scroll up",
        "rudi nyuma",
        "nipe WhatsApp"
    ]
    for s in samples:
        print(parse_command(s))
