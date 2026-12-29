# Public Project Texts

Draft commit subject lines, pull requests, documentation, and release notes in an objective and vendor-neutral manner. GitHub displays the most recent commit subject line next to every file and folder.

    - Specify the affected feature and the actual change—for example, "Open keyboard only after confirmation."
    - Omit promotional language, internal work notes, and unnecessary references to specific services or tools.
    - Retain technically required terms, license text, and copyright or attribution notices.
    - Before pushing, review the subject lines of all new commits, including any merge or squash commits.

## Public source boundary

Start each change from the current public branch. Port individual changes only. Keep the public app independent of streaming websites, their account forms, catalogue clients, domain lists, session handlers, host adapters and stream discovery code. Keep local profiles, generic Media3 controls, metadata, seasonal listings, timing data and update support.

Run `python3 scripts/check-public.py` before pushing. Review all new network calls, assets, translations and documentation manually too. Never upload local configuration or signing material. Build both variants and check licensing and source obligations for any binaries distributed separately.
