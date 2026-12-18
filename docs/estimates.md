# Interpreting body estimates

A complete weight and impedance pair from the same session is the minimum input. The optional local profile supplies height, age on the measurement date and sex. Changing the profile recalculates the display without replacing measured values.

| Display | Method |
|---|---|
| Fat | [Wu et al. (2015)](https://doi.org/10.1186/s12937-015-0041-0) estimated fat-free mass with a standing foot-to-foot equation. The reader subtracts that estimate from weight to obtain fat percentage. Shown for ages 18–75. |
| P3 fat | An [experimental model calibrated mainly on the Eufy P3](https://github.com/Skriipt/eufy-smart-scale-ble/blob/main/custom_components/eufy_smart_scale_ble/body_composition.py). Athlete mode affects this comparison. |
| P3 muscle | Estimated lean mass minus modelled bone mass in the same P3 model. This broad figure differs from skeletal muscle mass. |

The foot-to-foot study used a 50 kHz instrument in Taiwan. Neither model has been validated here on the C20. The two estimates share the same inputs, so agreement cannot establish accuracy. Hydration changes can influence both. [A comparison of 15 devices](https://pubmed.ncbi.nlm.nih.gov/36404739/) found wide variation in how well they tracked change. Compare consistent conditions over several weeks and treat small movements cautiously.
