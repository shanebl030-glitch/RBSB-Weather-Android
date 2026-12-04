# The shared sync module

An **exact copy** of the `sync` module of RBSB-Weather for Galaxy Watch
(repository `shanebl030-glitch/RBSB-Weather-Watch`, branch `claude/watch-installer`, commit `7f053fa`):
`src/`, `contract/`, `samples/` and `build.gradle.kts`. The watch decodes with this code; the phone
encodes with the same code, so a snapshot the phone sends is checked by exactly the rules the watch
applies before it is sent.

- `UPSTREAM.sha256` lists every file of `src/main`, `contract` and `samples` as copied. CI checks it
  (`sha256sum -c`), and the "Watch link" workflow also compares this folder with the watch
  repository's current `sync` folder.
- Never edit these files here. A change is made in the watch repository and copied across.

Created By Shane BlackbuRn
