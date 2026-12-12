import sys

from .cli import main
from .post_writer import WriterError

try:
    raise SystemExit(main())
except (ValueError, WriterError) as exc:
    print(f"Lỗi: {exc}", file=sys.stderr)
    raise SystemExit(1)
