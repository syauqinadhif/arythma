# ECG CNN — evaluasi test split CinC 2017

Split: `ml/splits/cinc2017.json`, seed 42, epoch terlatih 38.

F1 per kelas (apa adanya):

- N: 0.9060
- A: 0.8361
- O: 0.7690
- ~: 0.6486

F1 makro N/A/O (metrik CinC 2017): 0.8370

Confusion matrix (baris = label, kolom = prediksi):

| | N | A | O | ~ |
|---|---|---|---|---|
| N | 689 | 7 | 49 | 17 |
| A | 1 | 102 | 8 | 2 |
| O | 67 | 19 | 263 | 14 |
| ~ | 2 | 3 | 1 | 36 |

```
              precision    recall  f1-score   support

           N     0.9078    0.9042    0.9060       762
           A     0.7786    0.9027    0.8361       113
           O     0.8193    0.7245    0.7690       363
           ~     0.5217    0.8571    0.6486        42

    accuracy                         0.8516      1280
   macro avg     0.7569    0.8471    0.7899      1280
weighted avg     0.8586    0.8516    0.8525      1280
```
