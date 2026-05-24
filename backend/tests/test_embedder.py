import numpy as np
import pytest
from PIL import Image

from jemon.embedder import FakeEmbedder, build_embedder
from jemon.errors import EmbedderError


def _img(color: tuple[int, int, int]) -> Image.Image:
    return Image.new("RGB", (32, 32), color=color)


def test_fake_text_embedding_is_unit_length():
    e = FakeEmbedder()
    v = e.embed_text("dog catching a ball")
    assert v.shape == (e.dim,)
    assert v.dtype == np.float32
    assert abs(float(np.linalg.norm(v)) - 1.0) < 1e-5


def test_fake_text_embedding_is_deterministic():
    e = FakeEmbedder()
    a = e.embed_text("hello world")
    b = e.embed_text("hello world")
    assert np.allclose(a, b)


def test_fake_text_different_inputs_differ():
    e = FakeEmbedder()
    a = e.embed_text("dog")
    b = e.embed_text("cat")
    cos = float(np.dot(a, b))
    assert cos < 0.999


def test_fake_frames_embedding():
    e = FakeEmbedder()
    v = e.embed_frames([_img((255, 0, 0)), _img((255, 0, 0))])
    assert v.shape == (e.dim,)
    assert abs(float(np.linalg.norm(v)) - 1.0) < 1e-5


def test_fake_frames_different_content_differs():
    e = FakeEmbedder()
    a = e.embed_frames([_img((255, 0, 0))])
    b = e.embed_frames([_img((0, 255, 0))])
    assert not np.allclose(a, b)


def test_fake_frames_empty_raises():
    e = FakeEmbedder()
    with pytest.raises(EmbedderError):
        e.embed_frames([])


def test_build_unknown_backend_raises():
    with pytest.raises(EmbedderError):
        build_embedder("not-a-real-backend")


def test_build_fake_backend():
    e = build_embedder("fake")
    assert isinstance(e, FakeEmbedder)


@pytest.mark.slow
def test_clip_embedder_text_and_image_share_space():
    """Real CLIP: text and image embeddings live in the same 512-d space."""
    e = build_embedder("clip")
    t = e.embed_text("a photo of a cat")
    i = e.embed_frames([_img((128, 128, 128))])
    assert t.shape == i.shape == (e.dim,)
    assert abs(float(np.linalg.norm(t)) - 1.0) < 1e-3
    assert abs(float(np.linalg.norm(i)) - 1.0) < 1e-3
