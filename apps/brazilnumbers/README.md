# Brazil Numbers (Kivy)

Standalone Kivy Android app inside the NimaAgent repository.

## Build

The workflow `.github/workflows/brazilnumbers.yml` builds the app when files under
`apps/brazilnumbers/` change on `main`, or when manually dispatched.

It uses `ArtemSBulgakov/buildozer-action@v1` with
`workdir: apps/brazilnumbers`. The action's Docker build environment is based on
the official Kivy Buildozer image. The resulting APK is uploaded as the
`Brazil-Numbers-APK` workflow artifact.

## Files

- `main.py`: Kivy UI and weighted number generator.
- `buildozer.spec`: Android packaging configuration.
- `setup.sh`: Termux helper to clone/update this repository and download the font.
- Persian font is downloaded by the workflow before packaging.

## Number format

Each generated line follows `+55 DDD 9 XXXXXXXX`. DDD selection uses the
configured relative weights; the 8-digit subscriber part is random. The app
generates 20 unique strings per press.

**Important:** these are syntactically formatted random test values. They are
not verified as unassigned, inactive, or non-real phone numbers. Do not use
them to contact people or services.


Build workflow added to the main branch; a push to this directory starts the APK build.
