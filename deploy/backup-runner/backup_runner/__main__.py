"""CLI entrypoint for `python3 -m backup_runner`."""

from __future__ import annotations

import logging
import signal
import sys

from . import RUNNER_VERSION
from .config_store import RunnerEnv
from .engine import BackupEngine
from .server import create_server


def main() -> int:
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s %(levelname)s %(name)s: %(message)s",
    )
    logger = logging.getLogger("backup_runner")
    env = RunnerEnv.from_environ()
    if not env.runner_token:
        logger.error(
            "RUNNER_TOKEN is empty. Set RUNNER_TOKEN in %s/runner.env or environment.",
            env.state_dir,
        )
        return 2

    engine = BackupEngine(env, enable_scheduler=True)
    server = create_server(engine)

    def _shutdown(signum: int, _frame: object) -> None:
        logger.info("Received signal %s, shutting down...", signum)
        engine.stop_scheduler()
        server.shutdown()

    signal.signal(signal.SIGTERM, _shutdown)
    signal.signal(signal.SIGINT, _shutdown)

    logger.info(
        "Backup runner v%s listening on http://%s:%d (state=%s)",
        RUNNER_VERSION,
        env.runner_host,
        env.runner_port,
        env.state_dir,
    )
    try:
        server.serve_forever()
    finally:
        engine.stop_scheduler()
        server.server_close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
