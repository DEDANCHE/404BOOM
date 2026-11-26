# B2 partial implementation
- VA: correct nonlinear pitch droop by rotating the actual angle rather than scaling sine (which reverses the intended effect above quarter sample rate).
- ADD: cap normalization boost for weak partial banks; retain attenuation for strong banks. Artistic gain change requires preset regression.
- 808: normalize decay exponential to reach sustain at the decay/release boundary; release begins at sustain. This changes decay contour intentionally.
- FM and 808 saturation: not modified. Full engine compilation and audio tests pending.
- Validation: isolated mathematical checks only, not engine tests.
