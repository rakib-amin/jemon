"""FastAPI application entry point."""

from __future__ import annotations

import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from . import __version__
from .api.jobs import router as jobs_router
from .api.search import router as search_router
from .api.videos import router as videos_router
from .config import get_settings
from .db import init_db
from .errors import JemonError, NotFoundError, ValidationError
from .schemas import HealthOut
from .services import get_context, get_job_queue

log = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    settings = get_settings()
    log.info("starting jemon %s data_dir=%s embedder=%s",
             __version__, settings.data_dir, settings.embedder_backend)
    await init_db()
    get_job_queue().start()
    try:
        yield
    finally:
        await get_job_queue().stop()


def create_app() -> FastAPI:
    settings = get_settings()
    app = FastAPI(
        title="Jemon",
        version=__version__,
        description="Smart video search engine — semantic moment retrieval over uploaded videos.",
        lifespan=lifespan,
    )
    app.add_middleware(
        CORSMiddleware,
        allow_origins=list(settings.api_cors_origins),
        allow_credentials=False,
        allow_methods=["*"],
        allow_headers=["*"],
    )

    @app.exception_handler(NotFoundError)
    async def _nf(_: Request, exc: NotFoundError) -> JSONResponse:
        return JSONResponse(status_code=404, content={"error": "not_found", "detail": str(exc)})

    @app.exception_handler(ValidationError)
    async def _ve(_: Request, exc: ValidationError) -> JSONResponse:
        return JSONResponse(status_code=400, content={"error": "validation_error", "detail": str(exc)})

    @app.exception_handler(JemonError)
    async def _je(_: Request, exc: JemonError) -> JSONResponse:
        log.exception("unhandled JemonError: %s", exc)
        return JSONResponse(status_code=500, content={"error": "internal_error", "detail": str(exc)})

    app.include_router(videos_router)
    app.include_router(jobs_router)
    app.include_router(search_router)

    @app.get("/health", response_model=HealthOut, tags=["meta"])
    async def health() -> HealthOut:
        ctx = get_context()
        try:
            count = ctx.vector_store.count()
        except Exception:
            count = -1
        return HealthOut(
            status="ok",
            embedder=settings.embedder_backend,
            vector_count=count,
        )

    @app.get("/", tags=["meta"])
    async def root() -> dict[str, str]:
        return {"name": "jemon", "version": __version__, "docs": "/docs"}

    return app


app = create_app()
