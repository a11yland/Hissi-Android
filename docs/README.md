# Docs

Everything cross-platform lives in the central
[Hissi](https://github.com/a11yland/Hissi) repo (locally `../Hissi/`) and is
not duplicated here. The documents in this folder add what is Android-specific
and reference the central docs where they build on them.

| Central (Hissi) | What it covers |
|---|---|
| [business-requirements.md](https://github.com/a11yland/Hissi/blob/main/requirements/business-requirements.md) | the FR/NFR list both apps implement |
| [parity.md](https://github.com/a11yland/Hissi/blob/main/requirements/parity.md) | what Android implements, and where it deliberately differs from iOS |
| [architecture.md](https://github.com/a11yland/Hissi/blob/main/architecture/architecture.md) | goals, the shared core (`:core` here, `Shared/` on iOS), fetch paths, search, verdict, alert rules |
| [contracts/](https://github.com/a11yland/Hissi/tree/main/contracts) | transit API usage, seed catalog format, favorites export format |
| [policies/accessibility.md](https://github.com/a11yland/Hissi/blob/main/policies/accessibility.md) | accessibility target, shared rules, reporting |

| Android-specific | What it covers |
|---|---|
| [android-plan.md](android-plan.md) | stack decisions, port strategy, deliberate divergences from iOS |
| [android-distribution.md](android-distribution.md) | Play Console internal testing, signing, release checklist |
| [play-listing.md](play-listing.md) | the Play store listing text and assets |
