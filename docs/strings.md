# Strings and translations

## Catalogs

All user-facing text lives in `shared/src/commonMain/composeResources/values*/`. Add English only to `values/strings.xml` or `values/lampcord.xml` (Lampcord-specific keys). Translators maintain locale catalogs through Weblate. Missing translations fall back to base English at runtime.

Agents and contributors edit only base English catalogs. Never add, remove, rename, or reorder keys in `values-*/` locale catalogs, and never copy or sync English into locale catalogs. Weblate manages locale catalogs; manual edits cause merge conflicts.

Desktop and shared Compose code use `me.lampu.lampcord.shared.generated.resources.Res`. Android also uses the same Compose resources in shared/common code.

## Weblate

Configure the Weblate component as **Compose Multiplatform Resource** (`cmp-resource`), not Android String Resource. Android escaping (`\'`, `%%`) renders literally in Compose.

Recommended Weblate setup:
- Project: Lampcord
- Component: Lampcord shared strings
- File mask: `shared/src/commonMain/composeResources/values-*/strings.xml`
- Base file: `shared/src/commonMain/composeResources/values/strings.xml`
- Additional component or monolingual files as needed for `lampcord.xml`/`plurals.xml` (or keep `lampcord.xml` keys in base and let Weblate manage same-named files in locale dirs)
- File format: Compose Multiplatform Resource

If you want Weblate to manage all three catalog files, create components for:
- `values*/strings.xml`
- `values*/plurals.xml`
- `values*/lampcord.xml`

## Escapes

Use plain apostrophes and single `%` in shared text. Do not use Android-only `\'`, `\"`, or `%%` escapes. For a literal percent in formatted text, pass `%` as a separate argument when possible.

## Validation

```sh
python3 scripts/check_compose_resource_escapes.py
python3 scripts/check_translation_mechanics.py
python3 scripts/find_hardcoded_ui_strings.py
```
