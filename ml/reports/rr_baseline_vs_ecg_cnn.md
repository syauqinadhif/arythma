# Deteksi AF dari ECG: baseline RR vs CNN (CinC 2017, test split)

Test split: 1280 rekaman (`ml/splits/cinc2017.json`, seed 42; N 762, A 113, O 363, ~ 42). AF = positif, kelas lain = negatif.

| Metode | Training | Sensitivitas | Spesifisitas | Presisi | F1 AF |
|---|---|---|---|---|---|
| Baseline RR (nRMSSD > 0,1658, fit Youden di train; R-peak NeuroKit2) | tidak | 0,9204 | 0,6221 | 0,1908 | 0,3161 |
| ECG CNN (ResNet-1D, Keras / TFLite float16) | ya | 0,9027 | 0,9751 | 0,7786 | 0,8361 |

- Baseline: TP 104, FP 441, TN 726, FN 9 (`rr_baseline_cinc.json`). Tanpa kelas noise: F1 0,3371.
- CNN: TP 102, FP 29, TN 1138, FN 11 (dari confusion matrix `ecg_eval.md`).
- Sumber utama false positive baseline adalah kelas O (irama lain yang juga tidak teratur); CNN membedakannya jauh lebih baik.
- TFLite int8 (1,1 MB): F1 AF 0,8313, argmax sama dengan Keras pada 98,7% rekaman; float16 (2,1 MB) identik dengan Keras → float16 yang dipasang di app (`ecg_export_parity.json`).
- Catatan domain: CinC direkam dengan AliveCor (300 Hz). ECG Galaxy Watch4 (500 Hz, diturunkan ke 300 Hz di HP) belum dievaluasi; performa di jam bisa berbeda dan wajib diukur pada tahap validasi.
