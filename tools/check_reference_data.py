"""Compare common-project physics and crafting data from the repository root."""
import json
from pathlib import Path


def ingredient(entry):
    if isinstance(entry, str):
        return entry
    if "amount" in entry:
        if "tag" in entry:
            return ("#" + entry["tag"], entry["amount"] * 81)
        return (entry["fluid_tag"], entry["amount"])
    return entry["item"] if "item" in entry else "#" + entry["tag"]


def inputs(recipe):
    if "key" in recipe:
        return {key: ingredient(entry) for key, entry in recipe["key"].items()}
    entries = list(recipe.get("ingredients", []))
    for key in ("target", "ingredient", "fluid_ingredient"):
        if key in recipe:
            entries.append(recipe[key])
    entries.extend(recipe.get("fluid_ingredients", []))
    return [ingredient(entry) for entry in entries]


def output(result, reference, chance=None):
    return (result["id"], result.get("count", 1),
            round(result.get("chance", 1) if chance is None else chance, 7),
            result.get("amount", 0) * (81 if reference else 1), result.get("components", {}))


def result_entries(recipe):
    results = recipe.get("results", [recipe["result"]] if "result" in recipe else [])
    return results + recipe.get("fluid_results", []) + recipe.get("junks", [])


def outputs(recipe, reference, transitional_item=None):
    results = result_entries(recipe)
    normalized = []
    for index, result in enumerate(results):
        if result == "$result":
            result = transitional_item
        chance = None
        if reference and index == 0 and recipe["type"] == "create:sequenced_assembly":
            chance = result.get("chance", 1) / sum(r.get("chance", 1) for r in results)
        normalized.append(output(result, reference, chance))
    return normalized


def sequence(recipe, reference):
    steps = []
    transitional_item = recipe.get("transitional_item")
    for step in recipe.get("sequence", []):
        items = inputs(step)
        step_outputs = outputs(step, reference, transitional_item)
        if not reference:
            # Create Fly expands these placeholders into the initial input and final output.
            # A literal intermediate item would look equivalent but break the first or last step.
            if not items or items[0] != "$ingredient" or "$result" not in result_entries(step):
                raise ValueError(f"Missing sequenced assembly placeholders: {transitional_item}, {step}")
            items[0] = transitional_item["id"]
        time = step.get("processing_time")
        if reference and step["type"] == "create:cutting" and time is None:
            # The port supplies 50 ticks for the old omitted duration; Create Fly requires it.
            time = 50
        steps.append((step["type"], items, step_outputs, time, step.get("keep_held_item", False)))
    return steps


def normalize_recipe(recipe, reference):
    transitional_item = recipe.get("transitional_item")
    return (recipe["type"], inputs(recipe), sequence(recipe, reference), outputs(recipe, reference),
            output(transitional_item, reference) if transitional_item else None,
            recipe.get("pattern"), recipe.get("loops"), recipe.get("processing_time"),
            recipe.get("heat_requirement"), recipe.get("accept_mirrored", False),
            recipe.get("keep_held_item", False), recipe.get("category", "misc"))


def collect(reference):
    records = {}
    for module in ("aeronautics", "simulated", "offroad"):
        root = Path("reference/simulated-project", module, "common") if reference else Path(module)
        for source in ("generated", "main"):
            data = root / "src" / source / "resources/data"
            for path in sorted(data.rglob("*.json")):
                key = path.relative_to(data).as_posix()
                kind = key.split("/")[1]
                value = json.loads(path.read_text(encoding="utf-8-sig"))
                if kind == "recipe":
                    if not reference and key == "simulated/recipe/white_sail.json":
                        key = "create/recipe/white_sail.json"
                    value = normalize_recipe(value, reference)
                elif kind not in {"physics_block_properties", "floating_materials"}:
                    continue
                if key in records:
                    raise ValueError(f"Duplicate data: {key}")
                records[key] = value
    return records


def main():
    expected, actual = collect(True), collect(False)
    if not expected:
        raise SystemExit("Missing reference/simulated-project data")
    different = sorted(k for k in expected.keys() | actual.keys() if expected.get(k) != actual.get(k))
    for key in different:
        print(key, expected.get(key), actual.get(key))
    for kind in ("physics_block_properties", "floating_materials", "recipe"):
        keys = [k for k in expected if k.split("/")[1] == kind]
        print(kind, len(set(keys) - set(different)), "/", len(keys))
    return bool(different)


if __name__ == "__main__":
    raise SystemExit(main())
