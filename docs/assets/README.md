# README artwork

These illustrations introduce the project; they are not product screenshots or
proof of deployed infrastructure.

## Current README images

The project author supplied these three images after the
[prompt-writing discussion](image-prompts.md). The original full-resolution JPEGs
were copied into `readme/` without cropping, retouching, resizing or recompression.
The originals in Downloads were left untouched.

| Used for | Repository file | Original dimensions |
| --- | --- | --- |
| Header banner | [readme/setwise-hero.jpg](readme/setwise-hero.jpg) | 4128 x 1024 |
| Handwritten sticker strip | [readme/readme-stickers.jpg](readme/readme-stickers.jpg) | 4128 x 1024 |
| Proposed architecture | [readme/setwise-architecture.jpg](readme/setwise-architecture.jpg) | 2528 x 1696 |

Source filenames:

- Banner: `Create_GitHub_README_banner_257ac181_2K.jpg`
- Stickers: `Create_horizontal_sticker_strip_36ff656e_2K.jpg`
- Architecture: `Create_SetWise_architecture_illu…_5f704a04_2K.jpg`

The delivered sticker strip is JPEG with an opaque background, not a transparent
PNG. The illustrations include stylized lettering and embedded brand artwork;
essential technical explanations remain selectable text in the root README.

The architecture is a high-level plan. Its central HTTPS arrow visually compresses
the entry point: the intended request path remains **client -> Caddy -> Ktor/JVM**,
not a directly exposed application server. PostgreSQL stays private; S3 is separate
storage. Apple-specific validation remains pending. Updating an illustration does
not complete a feature or establish a running deployment.

The title still references the original light/dark PNG logo from the app asset
catalog directly. Those application logo files were not changed.

## Earlier local sketches

The earlier `readme-stickers.svg`/`.png` and `setwise-architecture.svg`/`.png` are
retained here as previous local sketches. They are **not editable sources of the
new author-supplied JPEGs**, and the root README no longer displays them.

## Future updates

Keep image paths and alt text in sync with the actual supplied files. Preserve the
charcoal/emerald/teal direction and the original app logo. When the architecture
changes, update its explanatory text and request a matching illustration rather
than silently claiming that an old image reflects the implementation. Update
feature checkboxes only after the corresponding implementation and checks land.
