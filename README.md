# Erratum

Erratum helps you track down data pack errors in Minecraft Java Edition. When Minecraft reports `Not a number: "bad"`, Erratum can tell you **which pack, which JSON file, and which field** to check. It keeps the original error in the log and leaves your files untouched.

## Find and fix a broken field

After a world fails to load or a data pack fails to reload, open `logs/latest.log` and search for `[Erratum]`. Here’s an example, split across lines for readability.

```text
[Erratum] pack=file/demo.zip file=data/demo/rules/example.json
[Erratum] $.items[1].count expected number, got "bad"
Not a number: "bad"
```

1. Open `demo.zip` and find `data/demo/rules/example.json` inside it.
2. Follow `$.items[1].count` from the root (`$`) to the `items` array. Indexes start at zero, so `[1]` means the **second** entry.
3. Check its `count` field. In this example, the second entry contains a string where Minecraft expects a number.

```json
{
  "items": [
    { "count": 1 },
    { "count": "bad" }
  ]
}
```

If the intended count is two, replace `"count": "bad"` with `"count": 2`. Save the corrected file in the pack, then reload the pack or reopen the world. Check the new log entries to confirm the error is gone.

## More error examples

### Missing field or explicit `null`?

```text
[Erratum] $.count expected integer, got <missing>
```

The object has no `count` field. Check for a typo like `"counts"`. If the field is missing and you want one item, add `"count": 1`.

```text
[Erratum] $.count expected integer, got null
```

The field is already there. Replace `null` in `"count": null` with an integer. Adding another `count` key would leave you with a duplicate.

### Is the problem in the list or the whole field?

The same JSON can produce different errors depending on what the pack format expects.

```json
{ "items": [{}] }
```

| Log excerpt | What to change |
| --- | --- |
| `$.items[0] expected number, got {}` | Keep the list. Replace the first entry with a number, as in `"items": [3]`. |
| `$.items expected string, got [{}]` | Replace the entire list with a string, as in `"items": "stone"`. |

### A field name contains a dot

```text
[Erratum] $.rules[1]["max.count"] expected integer, got "bad"
```

Open the second entry in `rules` and look for a single key named `max.count`. The dot is part of the name. Change `"max.count": "bad"` to an integer value such as `"max.count": 4`.

## When the log gives fewer clues

- **A path ending at `$` or a parent field** means Erratum couldn’t narrow the error down further. Use the original message to check the values under that path.
- **No pack or file name** means the code reading the data may not have passed that information along. Look just above the error for a resource name.
- **No `[Erratum]` entry** can occur when invalid JSON stops the parser before Minecraft checks the fields. Look for a line and column number in the parser error.

If the file belongs to a mod, check for an update or send the relevant log lines to the mod author. Include your Minecraft version, loader, and mod version.

---

Inspired by [Codecium](https://modrinth.com/mod/codecium) and [Cyanide](https://modrinth.com/mod/cyanide). Licensed under [Apache 2.0](LICENSE).

[Development and testing](DEVELOPMENT.md)
