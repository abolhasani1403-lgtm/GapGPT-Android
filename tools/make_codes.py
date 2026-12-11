#!/usr/bin/env python3
"""Generate activation codes for the EAD app.

A code has fifteen characters taken from digits, upper and lower case letters:

    EAD + <3 letters of the plan> + <1 letter of the duration> + <5 random characters> + <6 signature characters>

The plan is PLS for plus, PRO for pro and ULT for ultra. The duration is R for
one day, W for one week and M for one month. The signature is an HMAC-SHA256
over the plan, the duration, the device code of the phone and the random part,
so a code only works on the device it was made for and can be used once.

    python3 tools/make_codes.py PRO month ABCD2345 10
    python3 tools/make_codes.py ULTRA week ABCD2345

The salt has to match the one the app was built with
(-PgapgptLicenceSalt=..., default "ead-2026"). The device code is shown inside
the app on the activation screen.
"""
import hashlib
import hmac
import random
import sys

ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
DEVICE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
PREFIX = {"PLUS": "PLS", "PRO": "PRO", "ULTRA": "ULT"}
DURATION = {"day": "R", "week": "W", "month": "M"}
DEFAULT_SALT = "ead-2026"


def base62(data, length):
    out = "".join(ALPHABET[byte % 62] for byte in data)
    return out[:length].ljust(length, "0")


def clean_device(value):
    """Keeps only the device code characters and insists on exactly eight."""
    text = "".join(c for c in value.upper() if c in DEVICE_ALPHABET)
    if len(text) != 8:
        raise SystemExit("the device code must be exactly 8 characters (got %d)" % len(text))
    return text


def sign(serial, tier, duration, device, salt=DEFAULT_SALT):
    message = f"{tier}|{duration}|{device}|{serial}".encode("utf-8")
    digest = hmac.new(salt.encode("utf-8"), message, hashlib.sha256).digest()
    return base62(digest, 6)


def make_codes(tier, duration, device, count=1, salt=DEFAULT_SALT):
    codes = []
    for _ in range(count):
        serial = "".join(random.choice(ALPHABET) for _ in range(5))
        letter = DURATION[duration]
        codes.append(PREFIX[tier] + letter + serial + sign(serial, PREFIX[tier], letter, device, salt))
    return codes


def main(argv):
    tier = (argv[1] if len(argv) > 1 else "PRO").upper()
    tier = {"ULT": "ULTRA"}.get(tier, tier)
    duration = (argv[2] if len(argv) > 2 else "month").lower()
    device = argv[3] if len(argv) > 3 else ""
    count = int(argv[4]) if len(argv) > 4 else 1
    salt = argv[5] if len(argv) > 5 else DEFAULT_SALT
    if tier not in PREFIX:
        raise SystemExit("tier must be PLUS, PRO or ULTRA")
    if duration not in DURATION:
        raise SystemExit("duration must be day, week or month")
    device = clean_device(device)
    for code in make_codes(tier, duration, device, count, salt):
        print(code)


if __name__ == "__main__":
    main(sys.argv)