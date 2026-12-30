"""Prints a JavaScript file without comments: python tools/blockbench/strip_comments.py <file.js>.

The Blockbench MCP plugin's risky_eval rejects code containing comments; this strips /* */ blocks and // line comments
(outside strings) so gun_hands.js can be sent through it."""
import sys


def strip(src):
    out, i, n, quote = [], 0, len(src), None
    while i < n:
        ch = src[i]
        if quote:
            out.append(ch)
            if ch == "\\" and i + 1 < n:
                out.append(src[i + 1])
                i += 2
                continue
            if ch == quote:
                quote = None
            i += 1
        elif ch in "'\"`":
            quote = ch
            out.append(ch)
            i += 1
        elif src.startswith("/*", i):
            i = src.index("*/", i + 2) + 2
        elif src.startswith("//", i):
            while i < n and src[i] != "\n":
                i += 1
        else:
            out.append(ch)
            i += 1
    return "\n".join(line for line in "".join(out).splitlines() if line.strip())


if __name__ == "__main__":
    sys.stdout.write(strip(open(sys.argv[1], encoding="utf-8").read()) + "\n")
