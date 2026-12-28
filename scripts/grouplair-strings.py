#!/usr/bin/env python3
"""Grouplair: remove the Session name from user-visible strings in every locale.

Keeps factual names that must stay (who runs a server, what network/software is used):
Session (Technology) Foundation, Session software, Session Network, Session Nodes, Session Token.
"Session Pro" becomes "Pro"; every other "Session" (the app) becomes "Grouplair".
Idempotent. Usage: scripts/grouplair-strings.py app/src/main/res
"""
import glob, re, sys

KEEP = r'Session(?= (?:Technology Foundation|Foundation|software|Network|Nodes|Token)\b)'
STRING = re.compile(r'(<(?:string|item)\b[^>]*>)(.*?)(</(?:string|item)>)', re.S)

# ASCII-only word boundaries: CJK letters count as \w in Python, and "\nSession" follows an escaped newline.
BEFORE = r'(?:(?<=\\n)|(?<![A-Za-z0-9_{]))'
AFTER = r'(?![A-Za-z0-9_}])'

def fix_text(text: str) -> str:
    text = text.replace('https://getsession.org/download', 'https://grouplair.com')
    text = re.sub(BEFORE + r'Session Pro' + AFTER, 'Pro', text)
    text = re.sub(BEFORE + r'Sessions' + AFTER, 'Grouplairs', text)  # Scandinavian/German genitive
    # Finnish/Hungarian/Uzbek/Basque case endings glued to the name (Sessionin, Sessiont, Sessionning, Sessionko)
    text = re.sub(BEFORE + r'Session(in|ia|a|t|ning|ko)' + AFTER, lambda m: 'Grouplair' + m.group(1), text)
    return re.sub(BEFORE + r'(?!' + KEEP + r')Session' + AFTER, 'Grouplair', text)

def main(res_dir: str) -> None:
    changed = 0
    for path in glob.glob(f'{res_dir}/values*/strings.xml'):
        src = open(path, encoding='utf-8').read()
        out = STRING.sub(lambda m: m.group(1) + fix_text(m.group(2)) + m.group(3), src)
        if out != src:
            open(path, 'w', encoding='utf-8').write(out)
            changed += 1
    print(f'updated {changed} files')

if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else 'app/src/main/res')
