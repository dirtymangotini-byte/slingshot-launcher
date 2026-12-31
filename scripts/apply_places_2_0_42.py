from pathlib import Path

ADDED = '''### Added
- **Named places for predictions**: every learned place now has its own place id and name, not just Home, Work and a shared "other" place. Home and Work keep their automatic names. Other places get their own names ("Place 1", "Place 2", ...), and you can rename them, for example Gym or Tesco. A prediction rule can target one specific place, so an app rule for Gym fires at the gym and not at the Tesco down the road.
- **Places screen**: Predictions > Places lists the places learned on this phone with name, launch count, last seen, a distance hint and a small map. Rename or forget a place there. Home and Work can be renamed too and stay tied to their learned place. Locations stay on the phone. When location permission is off, the screen says places need location and has a button to allow it.
- **Old place rules still work**: saved rules that say Other still match the same generic other-place signal (any learned place that is not Home or Work). Rules that say Home or Work keep matching those places. New rules save the specific place id and name.
- **Event-driven**: place updates still run on launch and signal events. The Places screen has no polling.

'''

for rel in ("CHANGELOG.md", "lawnchair/assets/CHANGELOG.md"):
    p = Path(rel)
    s = p.read_text()
    if "**Named places for predictions**" in s:
        print("already", rel)
        continue
    head, rest = s.split("## [2.0.42]", 1)
    assert "### Fixed\n" in rest, rel
    rest = rest.replace("### Fixed\n", ADDED + "### Fixed\n", 1)
    p.write_text(head + "## [2.0.42]" + rest)
    print("updated", rel)
