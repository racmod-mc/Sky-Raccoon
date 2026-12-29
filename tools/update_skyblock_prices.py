#!/usr/bin/env python3
"""Build the bundled Hypixel SkyBlock price snapshot used by Raccoon Rare Drops.

The mod embeds the resulting ``skyblock_prices.tsv.gz`` so it can value drops (and skip
cheap ones) before its first online refresh. Prices come from the public Hypixel API:

* Bazaar: cheapest ``sell_summary`` offer per product (the ``/bz`` sell offer price);
* Auction House: lowest Buy-It-Now (``bin=true``) price per item name across all pages
  (the ``/ah`` lowest bin price).

At runtime the mod refreshes its own copy from the same endpoints, so no mod update is
needed when prices move.

Usage:
    python tools/update_skyblock_prices.py                        # fetch the public API
    python tools/update_skyblock_prices.py --bazaar bz.json --auctions-dir pages/
    python tools/update_skyblock_prices.py --output somewhere.tsv.gz

The output format matches ``SkyblockPricesCodec`` (gzip-compressed UTF-8 TSV):

    # raccoonmod-skyblock-prices v1
    # updated=<local fetch epochMillis>
    # count=<entries>
    B\t<PRODUCT_ID>\t<lowest bazaar sell offer>
    A\t<normalised item name>\t<lowest auction house BIN>
"""

from __future__ import annotations

import argparse
import concurrent.futures
import gzip
import json
import re
import sys
import time
import urllib.request
from pathlib import Path

BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar"
AUCTIONS_URL = "https://api.hypixel.net/v2/skyblock/auctions?page={page}"
PROJECT_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUTPUT = PROJECT_ROOT / "src/main/resources/assets/raccoonmod/skyblock_prices.tsv.gz"
HEADERS = {"User-Agent": "raccoonmod/1.0 (+skyblock prices snapshot)", "Accept": "application/json"}

SECTION_CODE = re.compile("\u00a7.")
LEGACY_COLOR_TOKEN = re.compile("%%[A-Za-z0-9_]+%%")
WHITESPACE = re.compile(r"\s+")


def normalize_name(name: str) -> str:
    """Same normalisation as SkyblockItemIndex.normalizeName (strip formatting, collapse spaces, lower-case)."""
    text = SECTION_CODE.sub("", name or "")
    text = LEGACY_COLOR_TOKEN.sub("", text)
    text = WHITESPACE.sub(" ", text)
    return text.strip().lower()


def positive_price(raw) -> int:
    if isinstance(raw, bool) or not isinstance(raw, (int, float)):
        return 0
    if raw <= 0 or raw != raw:  # NaN guard
        return 0
    return int(round(raw))


def fetch_json(url: str) -> dict:
    request = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.loads(response.read().decode("utf-8"))


def bazaar_prices(payload: dict) -> dict[str, int]:
    """product id -> cheapest positive sell_summary[].pricePerUnit."""
    if not payload.get("success", True):
        raise ValueError("Hypixel API returned success=false for the bazaar")
    prices: dict[str, int] = {}
    for product_id, product in (payload.get("products") or {}).items():
        if not isinstance(product, dict):
            continue
        offers = product.get("sell_summary")
        if not isinstance(offers, list):
            continue
        best = 0
        for offer in offers:
            if not isinstance(offer, dict):
                continue
            price = positive_price(offer.get("pricePerUnit"))
            if price > 0 and (best == 0 or price < best):
                best = price
        key = str(product_id).strip().upper()
        if key and best > 0:
            prices[key] = min(best, prices.get(key, best))
    return prices


def auction_prices(page: dict) -> dict[str, int]:
    """Lowest BIN (starting_bid of bin=true auctions) per normalised item name on one page."""
    if not page.get("success", True):
        raise ValueError("Hypixel API returned success=false for the auctions")
    lowest: dict[str, int] = {}
    for auction in page.get("auctions") or []:
        if not isinstance(auction, dict) or auction.get("bin") is not True:
            continue
        name = normalize_name(auction.get("item_name") or "")
        price = positive_price(auction.get("starting_bid"))
        if name and price > 0:
            lowest[name] = min(price, lowest.get(name, price))
    return lowest


def collect_auctions(args: argparse.Namespace) -> dict[str, int]:
    if args.auctions_dir:
        directory = Path(args.auctions_dir)
        pages = sorted(directory.glob("page-*.json"), key=lambda p: int(p.stem.split("-")[1]))
        if not pages:
            raise ValueError(f"no page-*.json files in {directory}")
        lowest: dict[str, int] = {}
        for page_path in pages:
            with open(page_path, "r", encoding="utf-8") as handle:
                for name, price in auction_prices(json.load(handle)).items():
                    lowest[name] = min(price, lowest.get(name, price))
        return lowest

    first = fetch_json(AUCTIONS_URL.format(page=0))
    total_pages = max(1, int(first.get("totalPages") or 1))
    lowest = dict(auction_prices(first))
    if total_pages > 1:
        with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
            futures = [pool.submit(fetch_json, AUCTIONS_URL.format(page=page)) for page in range(1, total_pages)]
            for future in concurrent.futures.as_completed(futures):
                for name, price in auction_prices(future.result()).items():
                    lowest[name] = min(price, lowest.get(name, price))
    print(f"Fetched {total_pages} auction page(s)")
    return lowest


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--bazaar", help="local JSON dump of the Hypixel bazaar API (skips the download)")
    parser.add_argument("--auctions-dir", help="directory of local page-N.json auction dumps (skips the download)")
    parser.add_argument("--workers", type=int, default=6, help="parallel auction page downloads (default 6)")
    parser.add_argument("--output", default=str(DEFAULT_OUTPUT), help="output .tsv.gz path")
    args = parser.parse_args()

    try:
        if args.bazaar:
            with open(args.bazaar, "r", encoding="utf-8") as handle:
                bazaar = bazaar_prices(json.load(handle))
        else:
            bazaar = bazaar_prices(fetch_json(BAZAAR_URL))
        auctions = collect_auctions(args)
    except Exception as exc:  # noqa: BLE001 - CLI boundary
        print(f"Could not build the price snapshot: {exc}", file=sys.stderr)
        return 1
    if not bazaar and not auctions:
        print("No prices found in the API payloads", file=sys.stderr)
        return 1

    fetched = int(time.time() * 1000)
    header = [
        "# raccoonmod-skyblock-prices v1",
        f"# updated={fetched}",
        f"# count={len(bazaar) + len(auctions)}",
    ]
    rows = [f"B\t{key}\t{bazaar[key]}" for key in sorted(bazaar)]
    rows += [f"A\t{key}\t{auctions[key]}" for key in sorted(auctions)]

    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(output, "wt", encoding="utf-8", newline="\n", compresslevel=9) as handle:
        handle.write("\n".join(header + rows) + "\n")

    print(f"Wrote {len(bazaar)} bazaar prices and {len(auctions)} auction lowest bins to {output}")
    print(f"Compressed size: {output.stat().st_size} bytes")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
