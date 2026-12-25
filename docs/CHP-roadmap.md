# Feuille de route `[CHP]`

The current CHP catalogue is listed under [engines and instrument banks](../README.md#engines-and-instrument-banks). CHP emulates register-based chips. The separate OLD engine ships synthesized machine kits, with its recorded banks and EPROM dumps removed.

Le profil **NES 2A03 NTSC** sert de base pour les extensions NES/Famicom.

> **État d’implémentation** : les profils ci-dessous sont livrés dans le moteur `[CHP]`, avec génération 16 pads, préécoute/export, styles de registres et persistance des patches. La curation récente de genres des moteurs de synthèse ne modifie pas le catalogue `[CHP]`.

## Extensions NES/Famicom

Chaque extension aura un profil distinct associé au 2A03 NTSC. La validation couvrira les registres audio, le niveau de mixage avec le 2A03 et le rendu des pads en préécoute et à l’export. [Documentation des extensions audio NES/Famicom](https://www.nesdev.org/wiki/Category:Expansion_audio)

| Extension | Canaux à intégrer |
| --- | --- |
| Konami VRC6 | Deux canaux pulse et un canal en dent de scie — livré |
| Konami VRC7 | Six canaux FM — livré |
| Nintendo MMC5 | Deux canaux pulse et un canal PCM — livré |
| Namco 163 | Jusqu’à huit canaux à table d’ondes — livré |
| Sunsoft 5B | Trois canaux PSG — livré |

## Autres puces

- **General Instrument AY‑3‑8910** — profil autonome livré avec tonalités, bruit et enveloppe matérielle.
- **HuC6280 (PC Engine / TurboGrafx‑16)** — profil autonome livré avec tables d’ondes, bruit et modes DDA.
- **Commodore SID 8580 PAL** — profil autonome livré avec oscillateurs, filtre résonant 12 dB et contrôle `CUT`/`RES`/`FENV`.
- **Philips SAA1099** — profil autonome livré avec 6 tonalités stéréo, bruit matériel et générateurs d’enveloppe.
- **Amiga Paula 8-Bit** — profil autonome livré avec quantification PCM 8-bit, filtres passe-bas et LED A500.
