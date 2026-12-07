#!/usr/bin/env python3
"""
Seed realistic demo data into the Fundraising Platform via its REST API.

Zero external dependencies (Python 3 standard library only).

Usage:
    python scripts/seed_demo_data.py
    python scripts/seed_demo_data.py --url http://localhost:8080
"""

from __future__ import annotations

import argparse
import json
import sys
import urllib.error
import urllib.request
from typing import Any


DEMO_PASSWORD = "password123"

DEMO_USERS = [
    {
        "username": "elena_k",
        "email": "elena.kovalenko@example.com",
        "password": DEMO_PASSWORD,
        "firstName": "Elena",
        "lastName": "Kovalenko",
        "phoneNumber": "+420777100201",
    },
    {
        "username": "marcus_dev",
        "email": "marcus.weber@example.com",
        "password": DEMO_PASSWORD,
        "firstName": "Marcus",
        "lastName": "Weber",
        "phoneNumber": "+491701112233",
    },
    {
        "username": "sofia_art",
        "email": "sofia.rossi@example.com",
        "password": DEMO_PASSWORD,
        "firstName": "Sofia",
        "lastName": "Rossi",
        "phoneNumber": "+393401234567",
    },
    {
        "username": "liam_green",
        "email": "liam.oconnor@example.com",
        "password": DEMO_PASSWORD,
        "firstName": "Liam",
        "lastName": "O'Connor",
        "phoneNumber": "+353871234567",
    },
    {
        "username": "noah_music",
        "email": "noah.lindholm@example.com",
        "password": DEMO_PASSWORD,
        "firstName": "Noah",
        "lastName": "Lindholm",
    },
    {
        "username": "clara_med",
        "email": "clara.novak@example.com",
        "password": DEMO_PASSWORD,
        "firstName": "Clara",
        "lastName": "Novak",
        "phoneNumber": "+420602987654",
    },
]

DEMO_CAMPAIGNS = [
    {
        "creator": "liam_green",
        "name": "Neighborhood Solar Microgrid",
        "goal": 12000,
        "description": (
            "Installing shared rooftop solar panels and battery storage for our "
            "community center so winter heating and evening classes run on clean energy."
        ),
    },
    {
        "creator": "clara_med",
        "name": "Mobile First-Aid Kits for Rural Clinics",
        "goal": 5000,
        "description": (
            "Funding 40 fully stocked trauma and emergency response packs for volunteer "
            "paramedics covering remote mountain villages."
        ),
    },
    {
        "creator": "sofia_art",
        "name": "Open-Access Youth Printmaking Studio",
        "goal": 3500,
        "description": (
            "Restoring a vintage etching press and buying non-toxic inks, paper, and "
            "protective gear for free weekend workshops for local teenagers."
        ),
    },
    {
        "creator": "marcus_dev",
        "name": "Refurbished Laptops for Student Coders",
        "goal": 4200,
        "description": (
            "Upgrading 20 business-grade laptops with SSDs and extra RAM for high-school "
            "students who don't have a computer at home for programming classes."
        ),
    },
    {
        "creator": "elena_k",
        "name": "Winter Shelter & Vet Care for Stray Dogs",
        "goal": 2500,
        "description": (
            "Insulated kennels, vaccinations, and warm food supplies for 35 rescued dogs "
            "waiting for adoption before the January freeze."
        ),
    },
    {
        "creator": "noah_music",
        "name": "Community Acoustic Instruments Library",
        "goal": 1800,
        "description": (
            "A lending library of guitars, ukuleles, and digital keyboards that anyone "
            "in the district can borrow for free for 30 days."
        ),
    },
    {
        "creator": "elena_k",
        "name": "Urban Pollinator Meadow & Beehives",
        "goal": 1500,
        "description": (
            "Transforming an unused 600 m2 concrete lot into a native wildflower meadow "
            "with wooden benches and educational signs for nearby elementary schools."
        ),
    },
    {
        "creator": "marcus_dev",
        "name": "Public Library 3D Printer & Repair Cafe",
        "goal": 2200,
        "description": (
            "Equipping a monthly neighborhood repair cafe with a reliable 3D printer "
            "for replacement spare parts and basic electronics diagnostic tools."
        ),
    },
]

# (donor_username, campaign_index, amount_eur, message)
DEMO_DONATIONS = [
    # Campaign 0: Solar Microgrid (goal 12000) -> 7650 raised (64%)
    ("marcus_dev", 0, 2500, "Clean local power is the best long-term investment."),
    ("clara_med", 0, 1800, "Happy to support this!"),
    ("elena_k", 0, 1200, "Rooting for the community center team."),
    ("sofia_art", 0, 950, "Can't wait to see the panels go up."),
    ("noah_music", 0, 700, "From our weekend benefit gig!"),
    ("marcus_dev", 0, 500, "Matching a colleague's pledge."),
    # Campaign 1: Mobile First-Aid Kits (goal 5000) -> 5450 raised (109% overfunded!)
    ("liam_green", 1, 1500, "Thank you to all the volunteer medics."),
    ("elena_k", 1, 1250, "Essential work, stay safe out there."),
    ("marcus_dev", 1, 1100, "Covering 8 full kits."),
    ("noah_music", 1, 850, "Grateful for what you do."),
    ("sofia_art", 1, 500, "Sending support from our studio."),
    ("clara_med", 1, 250, "Kicking off the final stretch!"),
    # Campaign 2: Printmaking Studio (goal 3500) -> 3180 raised (91%)
    ("elena_k", 2, 1100, "Youth art spaces matter so much."),
    ("noah_music", 2, 880, "Artists supporting artists."),
    ("liam_green", 2, 700, "Hope the press runs for another 50 years."),
    ("clara_med", 2, 500, "Love this initiative."),
    # Campaign 3: Refurbished Laptops (goal 4200) -> 2150 raised (51%)
    ("liam_green", 3, 900, "For 4 SSD upgrades and batteries."),
    ("sofia_art", 3, 650, "Every kid deserves a proper machine to learn on."),
    ("elena_k", 3, 600, "Great cause, Marcus!"),
    # Campaign 4: Winter Shelter for Stray Dogs (goal 2500) -> 2500 raised (100%)
    ("clara_med", 4, 950, "For vaccinations and warm blankets."),
    ("sofia_art", 4, 750, "Give the pups extra treats!"),
    ("marcus_dev", 4, 500, "Happy to help before winter hits."),
    ("noah_music", 4, 300, "Stay warm, little friends."),
    # Campaign 5: Instruments Library (goal 1800) -> 520 raised (29%)
    ("sofia_art", 5, 320, "One beginner classical guitar covered."),
    ("liam_green", 5, 200, "Awesome neighborhood idea."),
    # Campaign 6: Pollinator Meadow (goal 1500) -> 390 raised (26%)
    ("clara_med", 6, 240, "More bees and wildflowers please!"),
    ("marcus_dev", 6, 150, None),
    # Campaign 7: Repair Cafe (goal 2200) -> 0 raised (0% fresh campaign)
]

# (username, [campaign_indices])
DEMO_FAVOURITES = [
    ("elena_k", [0, 1, 2, 3]),
    ("marcus_dev", [0, 1, 4]),
    ("sofia_art", [0, 4, 5, 6]),
    ("liam_green", [1, 2, 3, 7]),
    ("noah_music", [0, 2, 4]),
    ("clara_med", [0, 4, 6]),
]


class ApiClient:
    def __init__(self, base_url: str) -> None:
        self.base_url = base_url.rstrip("/")

    def request(
        self,
        method: str,
        path: str,
        body: dict[str, Any] | None = None,
        token: str | None = None,
    ) -> tuple[int, Any]:
        url = f"{self.base_url}{path}"
        headers = {"Accept": "application/json"}
        data: bytes | None = None
        if body is not None:
            headers["Content-Type"] = "application/json"
            data = json.dumps(body).encode("utf-8")
        if token:
            headers["Authorization"] = f"Bearer {token}"

        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=15) as resp:
                raw = resp.read().decode("utf-8")
                return resp.status, (json.loads(raw) if raw else None)
        except urllib.error.HTTPError as err:
            raw = err.read().decode("utf-8", errors="replace")
            try:
                parsed = json.loads(raw) if raw else None
            except json.JSONDecodeError:
                parsed = raw
            return err.code, parsed


def ensure_user(client: ApiClient, user_spec: dict[str, Any]) -> tuple[str, dict[str, Any]]:
    status, data = client.request("POST", "/api/auth/register", body=user_spec)
    if status == 201:
        return data["accessToken"], data["customer"]
    if status == 409:
        status, data = client.request(
            "POST",
            "/api/auth/login",
            body={"login": user_spec["username"], "password": user_spec["password"]},
        )
        if status == 200:
            return data["accessToken"], data["customer"]
    raise RuntimeError(f"Failed to register/login {user_spec['username']}: HTTP {status} {data}")


def main() -> int:
    parser = argparse.ArgumentParser(description="Seed demo data into Fundraising Platform API.")
    parser.add_argument("--url", default="http://localhost:8080", help="Base URL of the running app")
    args = parser.parse_args()

    client = ApiClient(args.url)

    # Quick health check via public endpoint
    try:
        status, existing_campaigns = client.request("GET", "/api/fundraisings")
    except urllib.error.URLError as exc:
        print(f"[ERROR] Cannot reach {args.url}: {exc}", file=sys.stderr)
        return 1

    if status != 200:
        print(f"[ERROR] Unexpected status from GET /api/fundraisings: {status}", file=sys.stderr)
        return 1

    print(f"Connected to {args.url}. Seeding demo data...")

    # 1. Users
    tokens: dict[str, str] = {}
    users: dict[str, dict[str, Any]] = {}
    for spec in DEMO_USERS:
        token, customer = ensure_user(client, spec)
        tokens[spec["username"]] = token
        users[spec["username"]] = customer
    print(f"  Users ready:      {len(users)}")

    # 2. Campaigns (skip creating duplicates by exact name)
    existing_by_name = {c["name"]: c for c in (existing_campaigns or [])}
    campaigns: list[dict[str, Any]] = []
    created_campaigns = 0
    for spec in DEMO_CAMPAIGNS:
        if spec["name"] in existing_by_name:
            campaigns.append(existing_by_name[spec["name"]])
            continue
        status, created = client.request(
            "POST",
            "/api/fundraisings",
            body={
                "name": spec["name"],
                "goal": spec["goal"],
                "description": spec["description"],
            },
            token=tokens[spec["creator"]],
        )
        if status != 201:
            raise RuntimeError(f"Failed to create campaign '{spec['name']}': HTTP {status} {created}")
        campaigns.append(created)
        created_campaigns += 1
    print(f"  Campaigns ready:  {len(campaigns)} ({created_campaigns} newly created)")

    # 3. Donations (only seed for newly created campaigns, or if total donations == 0)
    _, existing_donations = client.request("GET", "/api/donations")
    created_donations = 0
    if created_campaigns > 0 or not existing_donations:
        for donor, camp_idx, amount, message in DEMO_DONATIONS:
            body: dict[str, Any] = {
                "fundraisingId": campaigns[camp_idx]["id"],
                "amount": amount,
                "description": message,
            }
            status, created = client.request(
                "POST", "/api/donations", body=body, token=tokens[donor]
            )
            if status != 201:
                raise RuntimeError(f"Failed to create donation by {donor}: HTTP {status} {created}")
            created_donations += 1
    print(f"  Donations added:  {created_donations}")

    # 4. Favourites (idempotent POST)
    fav_links = 0
    for username, camp_indices in DEMO_FAVOURITES:
        uid = users[username]["id"]
        token = tokens[username]
        for idx in camp_indices:
            cid = campaigns[idx]["id"]
            status, _ = client.request(
                "POST", f"/api/customers/{uid}/favourites/{cid}", token=token
            )
            if status != 204:
                raise RuntimeError(f"Failed to add favourite {username}->{idx}: HTTP {status}")
            fav_links += 1
    print(f"  Favourites set:   {fav_links}")

    print("\nDone! Demo accounts (password for all demo users: password123):")
    for spec in DEMO_USERS:
        print(f"  - @{spec['username']:<12} ({spec['email']})")
    print("  - @admin        (admin@example.com / admin123) [ADMIN]")
    print(f"\nOpen {args.url} in your browser.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
