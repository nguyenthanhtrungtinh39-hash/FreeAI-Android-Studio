import unittest
from types import SimpleNamespace

from benchmark_utils import (
    calculate_input_budget,
    get_model_context_limit,
    resolve_input_device,
)


class FakeModel:
    def __init__(self, embedding_device=None, parameter_devices=None):
        self.embedding_device = embedding_device
        self.parameter_devices = parameter_devices or []

    def get_input_embeddings(self):
        if self.embedding_device is None:
            return None
        return SimpleNamespace(weight=SimpleNamespace(device=self.embedding_device))

    def parameters(self):
        return iter(
            SimpleNamespace(device=device) for device in self.parameter_devices
        )


class BenchmarkRuntimeHelperTests(unittest.TestCase):
    def test_reads_standard_context_limit(self):
        self.assertEqual(
            get_model_context_limit(SimpleNamespace(max_position_embeddings=8192)),
            8192,
        )

    def test_falls_back_to_legacy_context_field(self):
        self.assertEqual(get_model_context_limit(SimpleNamespace(n_positions="2048")), 2048)

    def test_unknown_or_implausible_context_returns_none(self):
        self.assertIsNone(get_model_context_limit(SimpleNamespace()))
        self.assertIsNone(
            get_model_context_limit(SimpleNamespace(max_position_embeddings=1_000_000))
        )
        self.assertIsNone(
            get_model_context_limit(SimpleNamespace(max_position_embeddings="unknown"))
        )

    def test_input_budget_reserves_completion_context(self):
        self.assertEqual(calculate_input_budget(8192, 512, 4096), 3584)
        self.assertEqual(calculate_input_budget(1024, 128, 4096), 1024)
        self.assertEqual(calculate_input_budget(8192, 512, None), 8192)

    def test_input_budget_rejects_invalid_limits(self):
        with self.assertRaises(ValueError):
            calculate_input_budget(0, 10, None)
        with self.assertRaises(ValueError):
            calculate_input_budget(100, 0, None)
        with self.assertRaises(ValueError):
            calculate_input_budget(100, 100, 100)

    def test_uses_input_embedding_device_for_dispatched_models(self):
        device = SimpleNamespace(type="cuda", index=0)
        self.assertIs(resolve_input_device(FakeModel(embedding_device=device)), device)

    def test_falls_back_to_first_parameter_device(self):
        device = SimpleNamespace(type="cpu")
        self.assertIs(resolve_input_device(FakeModel(parameter_devices=[device])), device)

    def test_rejects_meta_or_parameterless_models(self):
        with self.assertRaisesRegex(RuntimeError, "not materialized"):
            resolve_input_device(
                FakeModel(embedding_device=SimpleNamespace(type="meta"))
            )
        with self.assertRaisesRegex(RuntimeError, "no parameters"):
            resolve_input_device(FakeModel())


if __name__ == "__main__":
    unittest.main()
