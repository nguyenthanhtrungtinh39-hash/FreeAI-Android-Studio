"""Focused tests for the real Transformers runtime without downloading model weights.

These tests verify loader policy and the runtime contract with deterministic fakes.
They do not claim that arbitrary third-party checkpoints are compatible.
"""
import sys
import types

from app import TransformersRuntime


class FakeTokenizer:
    pad_token_id = None
    eos_token_id = 2
    eos_token = "</s>"
    pad_token = None
    chat_template = "fake-template"

    @classmethod
    def from_pretrained(cls, model_id, **kwargs):
        assert model_id == "test/model"
        assert kwargs["trust_remote_code"] is False
        assert kwargs["use_fast"] is True
        return cls()


class FakeModel:
    last_load_options = {}

    def __init__(self):
        self.config = types.SimpleNamespace(max_position_embeddings=4096)
        self.eval_called = False
        self.cpu_called = False

    @classmethod
    def from_pretrained(cls, model_id, **kwargs):
        assert model_id == "test/model"
        assert kwargs["trust_remote_code"] is False
        assert kwargs["low_cpu_mem_usage"] is True
        cls.last_load_options = dict(kwargs)
        return cls()

    def to(self, device):
        assert device == "cpu"
        self.cpu_called = True
        return self

    def eval(self):
        self.eval_called = True
        return self


def install_fake_modules(monkeypatch, *, cuda=False, bf16=False):
    torch = types.ModuleType("torch")
    torch.float32 = "float32"
    torch.float16 = "float16"
    torch.bfloat16 = "bfloat16"
    torch.cuda = types.SimpleNamespace(
        is_available=lambda: cuda,
        is_bf16_supported=lambda: bf16,
    )
    transformers = types.ModuleType("transformers")
    transformers.AutoTokenizer = FakeTokenizer
    transformers.AutoModelForCausalLM = FakeModel
    monkeypatch.setitem(sys.modules, "torch", torch)
    monkeypatch.setitem(sys.modules, "transformers", transformers)
    return torch


def test_runtime_loads_cpu_in_fp32_and_sets_pad_token(monkeypatch):
    torch = install_fake_modules(monkeypatch, cuda=False)
    runtime = TransformersRuntime("test/model")

    runtime.load()

    assert runtime.loaded is True
    assert runtime._device == "cpu"
    assert runtime._model.cpu_called is True
    assert runtime._model.eval_called is True
    assert runtime._tokenizer.pad_token == runtime._tokenizer.eos_token
    assert runtime._context_limit == 4096
    assert FakeModel.last_load_options["torch_dtype"] == torch.float32
    assert "device_map" not in FakeModel.last_load_options


def test_runtime_loads_cuda_in_bf16_when_supported(monkeypatch):
    install_fake_modules(monkeypatch, cuda=True, bf16=True)
    runtime = TransformersRuntime("test/model")

    runtime.load()

    assert runtime.loaded is True
    assert runtime._device == "cuda"
    assert runtime._model.eval_called is True
    assert FakeModel.last_load_options["torch_dtype"] == "bfloat16"
    assert FakeModel.last_load_options["device_map"] == "auto"


def test_runtime_loads_cuda_in_fp16_without_bf16(monkeypatch):
    install_fake_modules(monkeypatch, cuda=True, bf16=False)
    runtime = TransformersRuntime("test/model")

    runtime.load()

    assert runtime.loaded is True
    assert runtime._device == "cuda"
    assert FakeModel.last_load_options["torch_dtype"] == "float16"
    assert FakeModel.last_load_options["device_map"] == "auto"


def test_runtime_keeps_unknown_context_as_unbounded_by_model_metadata(monkeypatch):
    install_fake_modules(monkeypatch, cuda=False)

    class UnknownContextModel(FakeModel):
        @classmethod
        def from_pretrained(cls, model_id, **kwargs):
            model = cls()
            model.config = types.SimpleNamespace()
            return model

    transformers = sys.modules["transformers"]
    transformers.AutoModelForCausalLM = UnknownContextModel
    runtime = TransformersRuntime("test/model")

    runtime.load()

    assert runtime.loaded is True
    assert runtime._context_limit is None
