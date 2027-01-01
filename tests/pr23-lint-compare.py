import collections
from pathlib import Path
import sys
import xml.etree.ElementTree as ET


def issues(path):
    root = ET.parse(path).getroot()
    return [i.attrib for i in root.findall('issue')]


def report(label, rows):
    counts = collections.Counter(x.get('severity', '?') for x in rows)
    print(f'{label}: {dict(sorted(counts.items()))}')
    for (severity, issue), count in sorted(collections.Counter((x.get('severity'), x.get('id')) for x in rows).items()):
        print(f'  {severity} {issue}: {count}')


a, b = map(issues, sys.argv[1:3])
report('BASE', a)
report('CANDIDATE', b)
# Code moved between Java files; compare diagnostic identity/message, not path or line.
key = lambda row: (row.get('severity'), row.get('id'), row.get('message'))
old = collections.Counter(map(key, a))
new = collections.Counter(map(key, b))
print('New diagnostics (by severity, issue ID and message):')
for (severity, issue, message), count in sorted((new - old).items()):
    print(f'  {count}x {severity} {issue}: {message}')
print('Removed diagnostics:')
for (severity, issue, message), count in sorted((old - new).items()):
    print(f'  {count}x {severity} {issue}: {message}')
