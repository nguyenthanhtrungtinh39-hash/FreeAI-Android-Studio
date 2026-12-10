"""Pure helpers for bounded, reproducible model benchmarking."""

def get_model_context_limit(config):
    """Return a plausible finite context window, or None when unknown."""
    raw = getattr(config, "max_position_embeddings", None)
    if raw is None:
        raw = getattr(config, "n_positions", None)
    try:
        value = int(raw)
    except (TypeError, ValueError):
        return None
    return value if 0 < value < 1_000_000 else None


def calculate_input_budget(max_input_tokens, max_new_tokens, context_limit):
    """Compute an input-token ceiling while reserving completion context."""
    if not isinstance(max_input_tokens, int) or max_input_tokens < 1:
        raise ValueError("max_input_tokens must be a positive integer")
    if not isinstance(max_new_tokens, int) or max_new_tokens < 1:
        raise ValueError("max_new_tokens must be a positive integer")
    if context_limit is None:
        return max_input_tokens
    if not isinstance(context_limit, int) or context_limit < 1:
        raise ValueError("context_limit must be a positive integer or None")
    remaining = context_limit - max_new_tokens
    if remaining < 1:
        raise ValueError("max_new_tokens leaves no room for prompt tokens")
    return min(max_input_tokens, remaining)


def resolve_input_device(model):
    """Resolve the input embedding device for models using automatic dispatch."""
    embedding_layer = model.get_input_embeddings()
    if embedding_layer is not None:
        device = embedding_layer.weight.device
    else:
        try:
            device = next(model.parameters()).device
        except StopIteration as exc:
            raise RuntimeError("Model has no parameters to determine input device") from exc
    if getattr(device, "type", None) == "meta":
        raise RuntimeError("Model input embeddings are not materialized")
    return device
