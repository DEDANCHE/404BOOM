# Feuille de route `[CHP]`

Le profil **NES 2A03 NTSC** sert de base pour les extensions NES/Famicom. Les chantiers ci-dessous sont planifiés.

> **Etat d’implementation** : les profils ci-dessous sont disponibles dans le moteur `[CHP]`, avec generation 16 pads, preview/export, styles de registres et persistance des patches.

## Extensions NES/Famicom

Chaque extension aura un profil distinct associé au 2A03 NTSC. La validation couvrira les registres audio, le niveau de mixage avec le 2A03 et le rendu des pads en préécoute et à l’export. [Documentation des extensions audio NES/Famicom](https://www.nesdev.org/wiki/Category:Expansion_audio)

| Extension | Canaux à intégrer |
| --- | --- |
| Konami VRC6 | Deux canaux pulse et un canal en dent de scie |
| Konami VRC7 | Six canaux FM |
| Nintendo MMC5 | Deux canaux pulse et un canal PCM |
| Namco 163 | Jusqu’à huit canaux à table d’ondes |
| Sunsoft 5B | Trois canaux PSG |

## Autres puces prévues

- **General Instrument AY‑3‑8910**. Ajouter un profil autonome avec ses canaux de tonalité, son générateur de bruit et son enveloppe matérielle.
- **HuC6280 (PC Engine / TurboGrafx‑16)**. Ajouter un profil autonome basé sur la lecture de tables d’ondes, avec les modes bruit et DDA.
