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


def sequence(recipe):
    steps = []
    for step in recipe.get("sequence", []):
        items = inputs(step)
        if items and items[0] == "$ingredient":
            items[0] = recipe["transitional_item"]["id"]
        steps.append((step["type"], items))
    return steps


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
                    results = value.get("results", [value["result"]] if "result" in value else [])
                    results = results + value.get("fluid_results", []) + value.get("junks", [])
                    outputs = []
                    for index, result in enumerate(results):
                        chance = result.get("chance", 1)
                        if reference and index == 0 and value["type"] == "create:sequenced_assembly":
                            chance /= sum(r.get("chance", 1) for r in results)
                        amount = result.get("amount", 0) * (81 if reference else 1)
                        outputs.append((result["id"], result.get("count", 1), round(chance, 7), amount))
                    value = (value["type"], inputs(value), sequence(value), outputs, value.get("pattern"), value.get("loops"),
                             value.get("processing_time"), value.get("heat_requirement"))
                elif kind not in {"physics_block_properties", "floating_materials"}:
                    continue
                if key in records:
                    raise ValueError(f"Duplicate data: {key}")
                records[key] = value
    return records


expected, actual = collect(True), collect(False)
if not expected:
    raise SystemExit("Missing reference/simulated-project data")
different = sorted(k for k in expected.keys() | actual.keys() if expected.get(k) != actual.get(k))
for key in different:
    print(key, expected.get(key), actual.get(key))
for kind in ("physics_block_properties", "floating_materials", "recipe"):
    keys = [k for k in expected if k.split("/")[1] == kind]
    print(kind, len(set(keys) - set(different)), "/", len(keys))
raise SystemExit(bool(different))
