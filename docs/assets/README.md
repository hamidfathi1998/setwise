# README artwork

These illustrations introduce the project; they are not product screenshots or
proof of deployed infrastructure.

## Current README images

The project author supplied clearer replacement images after the
[prompt-writing discussion](image-prompts.md). The earlier 2K exports contained
softened lettering in the source pixels; no repository-side compression caused
that appearance. These replacements are smaller in pixel dimensions but have
clearer text. They were copied into `readme/` without cropping, retouching,
upscaling or recompression. The source files in Downloads were left untouched.

| Used for | Repository file | Original dimensions |
| --- | --- | --- |
| Header banner | [readme/setwise-hero.jpg](readme/setwise-hero.jpg) | 2064 x 512 |
| Handwritten sticker strip | [readme/readme-stickers.jpg](readme/readme-stickers.jpg) | 2064 x 512 |
| Proposed architecture | [readme/setwise-architecture.jpg](readme/setwise-architecture.jpg) | 1264 x 848 |
| PR testing workflow | [readme/setwise-ci-flow.jpg](readme/setwise-ci-flow.jpg) | 1376 x 768 |

Source filenames:

- Banner: `Create_GitHub_README_banner_257ac181.jpg`
- Stickers: `Create_horizontal_sticker_strip_36ff656e.jpg`
- Architecture: `Create_SetWise_architecture_illu…_5f704a04.jpg`
- PR testing workflow: `SetWise_testing_workflow_illustr…_0d610165.jpg`

The PR workflow image was supplied separately and copied byte-for-byte as JPEG,
without resizing or recompression. It illustrates the check/fix cycle, not a
successful CI run or proof of configured branch protection. Its "Android device
tests" label refers to emulator instrumentation tests; iOS uses Apple's Simulator.
The root README links each illustration to its original repository image for
full-size viewing.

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
