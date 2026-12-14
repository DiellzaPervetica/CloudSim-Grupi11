# CloudSim, Grupi 11

Diellza Përvetica dhe Fatjeta Gashi — Menaxhimi i Burimeve në Cloud Computing, Lab. 2.

Projekti zgjeron shembullin IqrMc me politikën Adaptive Energy-Aware VM Allocation në Java dhe CloudSim 3.0.3. Raporti ndjek formatin e dokumentit të dhënë nga përdoruesi dhe ka 12 referenca të verifikuara, të cituara në tekst.

**Gjendja më 14 dhjetor 2026:** korrigjimet teknike janë verifikuar në 302 simulime të reja. README, CSV-të, raporti Word/PDF/Markdown dhe prezantimi përmbajnë rezultatet e reja. Shihni [përmbledhjen teknike](TEKNIKA_E_RREGULLUAR.md).

## Hapja dhe ekzekutimi

Hapni dosjen në VS Code. Në Windows klikoni `hap_interface.bat`: serveri Java hap ndërfaqen në http://127.0.0.1:8765. Ajo lexon rezultatet e skenarit kryesor me rezervim të plotë RAM/BW. Play/pause dhe timeline rishfaqin CSV-të; “Ekzekuto në Java” nis dy simulime të reja reale dhe pastaj ngarkon matjet.

Kërkohet JDK 8+ me java/javac në PATH ose JAVA_HOME. Skripti Windows zbulon edhe JDK-në lokale të kësaj hapësire pune, nëse ekziston. Java nuk përfshihet në ZIP dhe duhet instaluar në një kompjuter tjetër. Nuk kërkohet Azure, Docker ose një VM reale.

Nga terminali brenda `CloudSim_Grupi11`:

```bat
run.bat test
python -m unittest -v test_verification
run.bat demo
run.bat enhanced
python analyze_enhanced.py
hap_interface.bat
```

- `test`: 59 kontrolle Java (9 numerike, 38 vendimesh/burimesh/rrjeti, 12 matjesh/energjie). `python -m unittest -v test_verification` ekzekuton 11 teste të verifikuesit.
- `demo`: dy prova me hyrjet e datës 20110303, fara 11, sipas konfigurimit të raportit. Daljet shkojnë në `results/custom_reserved_*`; nuk hyjnë në 302 rastet aktive.
- `enhanced`: kalibron 49 konfigurime (45 në grid-in fillestar dhe 4 rafinime lokale) me pesë fara të çiftuara në ditën 20110322 dhe ekzekuton 52 raste testimi në tri ditë të ndara; 302 raste gjithsej.
- `analyze_enhanced.py`: verifikon mbulimin 0-86400 s, rikalkulon SLA-në dhe energjinë SPECpower nga intervalet, kontrollon kalibrimin dhe krijon tabela/grafikë; kërkon Python 3 dhe matplotlib (`python -m pip install matplotlib`). Për verifikim numerik pa matplotlib përdorni `python analyze_enhanced.py --no-figures`. Python përdoret vetëm për analizë, jo për simulimin.

Për një provë të vetme:

```bat
run.bat reserved-single 20110303 11 120 80 adaptive 1800
run.bat reserved-single 20110303 11 120 80 iqrmc_safe 1800
```

Në `reserved-single`, parametrat lexohen nga `results/calibration_selection.json`; argumenti i fundit ruhet për pajtueshmërinë e sintaksës. Në Linux/macOS përdorni `sh run.sh test`, `sh run.sh demo`, `sh run.sh enhanced` ose `sh run.sh interface`.

## Rezultatet teknike pas korrigjimeve

80 hosta heterogjenë, 120 VM, RAM/BW i rezervuar plotësisht, dy rack-e dhe core 10 Gbit/s. 15 çifte = tri ditë × pesë fara.

| Metrika | IQR-MC pa dublime | Adaptiv i kalibruar |
| --- | --- | --- |
| Energji mesatare (kWh) | 89,4843 | 93,2050 |
| Migrime mesatare | 206,13 | 89,20 |
| Mungesa e CPU-së (%) | 0,13561 | 0,03725 |

Adaptivi ul migrimet 56,73% dhe mungesën e CPU-së 72,53%, por rrit energjinë 4,16%. Me core të kufizuar 50 Mbit/s, në ditën 20110303/pesë fara, energjia është 106,9415 kWh për referencën dhe 89,9757 kWh për adaptivin (15,86% më pak). Këto janë rezultate të simulatorit, të kushtëzuara nga modeli konservativ i radhëve të migrimit.

Kalibrimi i veçuar zgjodhi cooldown 1800 s, risk 0,00 dhe low-load 0,30. Pragu i fortë i CPU-së mbetet aktiv. Peshat dhe horizonti janë heuristika, pa pretendim optimaliteti. Raporti shpjegon edhe rastet pa përmirësim.

## Dokumentet dhe gjurmimi i rezultateve

```text
dokumente/Raporti_Grupi11.docx        raporti sipas formatit të kërkuar
dokumente/Raporti_Grupi11.pdf         kopja për lexim/dorëzim
dokumente/Raporti.md                 burimi tekstual i raportit
dokumente/Prezantimi_Grupi11.pptx     slajde të redaktueshme me shënime
dokumente/Prezantimi_Grupi11.pdf      slajde për lexim
dokumente/Udhezues_prezantimi.md      skenari i demonstrimit dhe pyetje
results/enhanced_metrics.csv         302 simulimet e reja
results/enhanced_pairs.csv           15 çiftet kryesore
results/enhanced_summary.json        mesataret dhe analizat
results/enhanced_verification.json   verifikimi i 302 rasteve
results/technical_validation.json    provat e korrigjimeve dhe versionet
results/technical_validation.json    provat e korrigjimeve dhe versionet
results/calibration.csv              grid-i me 45 konfigurime
results/calibration_selection.json   zgjedhja e ruajtur para testimit
results/unit_tests.txt               dalja e 59 kontrolleve Java
results/all_metrics.csv              63 simulimet historike CPU-only
results/verification.json            verifikimi i atyre 63 rasteve
src/main/java/al/grupi11/cloudsim/    kodi Java
workload/                           gjurmët PlanetLab të publikimit zyrtar
lib/                                bibliotekat e nevojshme për simulimin
vendor/                             burimet/licencat e varësive
```

Çdo dosje ekzekutimi ka `metrics.csv`, `workload_manifest.csv` me SHA-256, `initial_placement.csv`, `vm_state.csv`, `host_state.csv`, `timeseries.csv`, `migrations.csv` dhe `run.properties`. Provat e reja shtojnë `resource_state.csv`, `network_reservations.csv` dhe `energy_intervals.csv`; politika adaptive shton `decision_audit.csv`.

Grupet aktive: 250 kalibrim (49 konfigurime × pesë fara plus pesë baseline); 30 kryesore, 10 rrjet, 12 ndjeshmëri. Verifikimi kontrollon 12 883 360 gjendje burimesh, 37 553 rezervime rrjeti dhe 9 920 720 intervale energjie. RAM/BW të VM-ve dhe rezervimet e rrjetit verifikohen veçmas; modeli nuk simulon konkurrencën e trafikut të aplikacioneve me migrimet. SLA dhe energjia rikalkulohen në mënyrë të pavarur; çdo histori mbulon 0-86400 s.

## Modeli i burimeve dhe rrjetit

`HistoryVm` ruan kërkesën nominale RAM/BW kur aktivizohet rezervimi. `ReservedPowerHost` e mban VM-në derisa të përfundojë puna, edhe me CPU zero; hosti i zënë konsumon idle power. `MigrationNetwork` rezervon uplink-et, ToR-at dhe core-in për rrugën e çdo migrimi. VM-ja mbetet inMigration edhe kur pret në radhë, prandaj prova e rrjetit është konservative. Nuk ka pre-copy, dirty pages, trafik paketash, energji switch-esh ose ftohjeje.

Cloudlet RAM/BW Null nuk janë gjurmë reale memoriesh. Rezervimi konstant është zgjedhje e modelit të projektit. CPU-ja vjen nga PlanetLab; çdo VM ka një cloudlet me 216000000 MI. Horizon-i është 24 orë; punët nuk kërkohet të përfundojnë brenda tij. SLATAH përdor kohën me CPU aktive, ndërsa energjia përfshin edhe hostin me VM dhe CPU zero. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje. Gjendja pa punë regjistrohet në t=0 dhe ngarkesa reale në dorëzimin fillestar t=0,1 s. CPU integrohet me trapez; ndezja/fikja nga prania e VM-ve zbatohet në çastin e ngjarjes. Nuk ka energji nisjeje.

## Eksperimentet historike mbahen veç

63 rastet CPU-only ruajnë supozimet e shembullit fillestar. Aty RAM/BW me UtilizationModelNull janë zero pas instancimit dhe sjellja origjinale mund të largojë VM me CPU zero. Energjia 19,8546 → 18,1213 kWh dhe ulja 8,73% i përkasin atij modeli, jo konfigurimit kryesor të ri. Versioni origjinal IQR-MC ka regjistrime të dyfishta migrimi brenda një cikli; 16 kontrollet e veçojnë këtë sjellje. Në skenarin e ri të dy politikat përdorin referencën pa dublime dhe të njëjtat burime.

Arkivi CPU-only i përket revisionit `2aa8323`; korrigjimi i score-it adaptiv mund të ndryshojë rezultatet në kodin aktual. Për riprodhim identik përdorni atë revision në një checkout të veçuar. Komandat e modelit historik janë `run.bat legacy-demo`, `run.bat suite`, `run.bat sensitivity`, `run.bat original`, `run.bat sanity`, pastaj `python analyze.py` dhe `python verify_results.py`. Mos bashkoni këto rezultate me grupet `enh_*`. `single` është komandë për modelin historik; `reserved-single` është për modelin e ri.

`PROVENANCE.json` përshkruan versionet dhe skenarët; `SHA256SUMS.txt` lejon kontrollin e integritetit. Licencat dhe atribuimet e CloudSim/varësive janë në paketë. Ndërfaqja është shtesë e projektit mbi CloudSim dhe shërben vetëm në loopback.
