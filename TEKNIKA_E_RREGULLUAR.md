# Korrigjimet teknike - Grupi 11

Përfunduar më 14 dhjetor 2026. Tri gjetjet e auditit janë korrigjuar dhe verifikuar.

- Hostat me VM dhe CPU zero mbeten të ndezur dhe mund të konsolidohen; semantika është e njëjtë në referencën dhe politikën adaptive.
- Fuqia marxhinale llogaritet nga e njëjta gjendje provizore para/pas vendosjes së VM-së.
- Migrimi respekton rezervimet reale të bandwidth-it në të dy endpoint-et; kostoja e payback-ut përfshin kufirin e fuqisë së dy hosteve.
- Kalibrimi krahason 49 konfigurime (45 në grid-in fillestar dhe katër rafinime lokale) me pesë fara të çiftuara dhe përdor vetëm ditën 20110322; tri ditët e testimit mbeten të papërdorura gjatë zgjedhjes.
- Historikët fillojnë në t=0; dorëzimi real i punës regjistrohet në t=0,1 s. Metrikat mbulojnë të gjithë intervalin deri në 86400 s.
- Energjia eksportohet për çdo host/interval dhe rikalkulohet në Python nga kurbat SPECpower. Ndryshimet e pranisë së VM-ve hyjnë në fuqi në çastin e ngjarjes; CPU integrohet me trapez.
- Verifikuesi kontrollon realisht ndarjen e kalibrimit nga testimi, funksionin e zgjedhjes dhe parametrat e ruajtur. Regjistrimet e testeve nuk janë më numra të supozuar në raportin e analizës.

## Verifikimi

59 kontrolle Java dhe 11 teste Python kaluan. U riekzekutuan 302 simulime; 63 rastet historike u verifikuan përsëri dhe dy simulime përmes API-së së ndërfaqes dolën byte-identike me rastet përkatëse kryesore.

Kontrolli i ri përfshin 12,883,360 gjendje burimesh, 37,553 rezervime migrimi dhe 9,920,720 intervale energjie. Rezultati është [PASS](results/enhanced_verification.json). Provat e versioneve dhe të kodit janë te [technical_validation.json](results/technical_validation.json).

```bat
run.bat test
python -m unittest -v test_verification
run.bat enhanced
python analyze_enhanced.py --no-figures
python verify_results.py
```

Për grafikë përdoret `python analyze_enhanced.py` me matplotlib të instaluar. Kalibrimi zgjodhi cooldown 1800 s, risk 0,00 dhe low-load 0,30; u zgjodh vetëm në ditën 20110322 dhe u testua në tri ditë të papërdorura.

## Rezultatet e reja

| Metrika | IQR-MC pa dublime | Adaptiv i kalibruar |
| --- | --- | --- |
| Energji mesatare (kWh) | 89,4843 | 93,2050 |
| Migrime mesatare | 206,13 | 89,20 |
| Mungesa e CPU-së (%) | 0,13561 | 0,03725 |

Adaptivi ul migrimet 56,73% dhe mungesën e CPU-së 72,53%, por rrit energjinë 4,16%. Me core të kufizuar 50 Mbit/s, në ditën 20110303/pesë fara, energjia është 106,9415 kWh për referencën dhe 89,9757 kWh për adaptivin (15,86% më pak). Këto janë rezultate të simulatorit, të kushtëzuara nga modeli konservativ i radhëve të migrimit.

Në 15 çiftet kryesore, diferenca mesatare e energjisë është +3,72 kWh (95% CI 2,36 deri 5,08); diferenca e migrimeve është -116,93 (-136,89 deri -96,97). Kjo mbështet raportimin e kompromisit energji/SLA dhe nuk jep pretendim për kursim energjie në skenarin kryesor.

Korrigjimet nuk e kthejnë algoritmin në zgjidhje me kursim universal energjie. Përfitimet dhe kompromisi duhen raportuar me këto shifra të reja. Rezultati i rrjetit mbetet i kushtëzuar nga rezervimet seriale dhe penaliteti gjatë pritjes. Trafiku i aplikacioneve dhe migrimeve janë ende shtresa të ndara të modelit; nuk janë një simulim i përbashkët i trafikut fizik.

README, faqja hyrëse, të dhënat CSV, grafikat e rezultateve, raporti Word/PDF/Markdown, prezantimi dhe prejardhja janë përditësuar. Arkivi CPU-only ruan rezultatet e revisionit `2aa8323`.
