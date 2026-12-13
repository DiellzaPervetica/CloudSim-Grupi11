# CloudSim, Grupi 11

Diellza Përvetica dhe Fatjeta Gashi — Menaxhimi i Burimeve në Cloud Computing, Lab. 2.

Projekti zgjeron shembullin IqrMc me politikën Adaptive Energy-Aware VM Allocation në Java dhe CloudSim 3.0.3. Raporti ndjek formatin e dokumentit të dhënë nga përdoruesi dhe ka 12 referenca të verifikuara, të cituara në tekst.

## Hapja dhe ekzekutimi

Hapni dosjen në VS Code. Në Windows klikoni `hap_interface.bat`: serveri Java hap ndërfaqen në http://127.0.0.1:8765. Ajo lexon rezultatet e skenarit kryesor me rezervim të plotë RAM/BW. Play/pause dhe timeline rishfaqin CSV-të; “Ekzekuto në Java” nis dy simulime të reja reale dhe pastaj ngarkon matjet.

Kërkohet JDK 8+ me java/javac në PATH ose JAVA_HOME. Skripti Windows zbulon edhe JDK-në lokale të kësaj hapësire pune, nëse ekziston. Java nuk përfshihet në ZIP dhe duhet instaluar në një kompjuter tjetër. Nuk kërkohet Azure, Docker ose një VM reale.

Nga terminali brenda `CloudSim_Grupi11`:

```bat
run.bat test
run.bat demo
run.bat enhanced
python analyze_enhanced.py
hap_interface.bat
```

- `test`: 9 kontrolle numerike dhe 18 kontrolle vendimesh, burimesh e rrjeti.
- `demo`: dy prova me hyrjet e datës 20110303, fara 11, sipas konfigurimit të raportit. Daljet shkojnë në `results/custom_reserved_*`; nuk hyjnë në 72 rastet e raportit.
- `enhanced`: kalibron 9 konfigurime në ditën 20110322 dhe pastaj ekzekuton të 72 rastet e reja. Mbishkruan dosjet përkatëse të rezultateve. Parametrat e zgjedhur ruhen para testimit.
- `analyze_enhanced.py`: rikalkulon/verifikon metrikat nga historikët dhe krijon tabela/grafikë; kërkon Python 3 dhe matplotlib (`python -m pip install matplotlib`). Python përdoret vetëm për analizë, jo për simulimin.

Për një provë të vetme:

```bat
run.bat reserved-single 20110303 11 120 80 adaptive 1800
run.bat reserved-single 20110303 11 120 80 iqrmc_safe 1800
```

Në `reserved-single`, parametrat lexohen nga `results/calibration_selection.json`; argumenti i fundit ruhet për pajtueshmërinë e sintaksës. Në Linux/macOS përdorni `sh run.sh test`, `sh run.sh demo`, `sh run.sh enhanced` ose `sh run.sh interface`.

## Rezultatet kryesore të dorëzimit

80 hosta heterogjenë, 120 VM, RAM/BW i rezervuar plotësisht, dy rack-e dhe core 10 Gbit/s. 15 çifte = tri ditë × pesë fara.

| Metrika | IQR-MC pa dublime | Adaptiv i kalibruar |
| --- | --- | --- |
| Energji mesatare (kWh) | 91,0640 | 96,3964 |
| Migrime mesatare | 315,73 | 76,73 |
| Mungesa e CPU-së (%) | 0,25925 | 0,04052 |

Adaptivi ul migrimet 75,70% dhe mungesën e CPU-së 84,37%, por rrit energjinë 5,86%. Me core të kufizuar 50 Mbit/s, në ditën 20110303/pesë fara, energjia është 128,5432 kWh për referencën dhe 96,4985 kWh për adaptivin (24,93% më pak). Këto janë rezultate të simulatorit, të kushtëzuara nga modeli konservativ i radhëve të migrimit.

Kalibrimi i veçuar zgjodhi cooldown 1800 s dhe peshë risku 0. Pragu i fortë i CPU-së mbetet aktiv. Peshat dhe horizonti janë heuristika, pa pretendim optimaliteti. Raporti shpjegon edhe rastet pa përmirësim.

## Dokumentet dhe gjurmimi i rezultateve

```text
dokumente/Raporti_Grupi11.docx        raporti sipas formatit të kërkuar
dokumente/Raporti_Grupi11.pdf         kopja për lexim/dorëzim
dokumente/Raporti.md                 burimi tekstual i raportit
dokumente/Prezantimi_Grupi11.pptx     slajde të redaktueshme me shënime
dokumente/Prezantimi_Grupi11.pdf      slajde për lexim
dokumente/Udhezues_prezantimi.md      skenari i demonstrimit dhe pyetje
results/enhanced_metrics.csv         72 simulimet e reja
results/enhanced_pairs.csv           15 çiftet kryesore
results/enhanced_summary.json        mesataret dhe analizat
results/enhanced_verification.json   verifikimi i 72 rasteve
results/calibration.csv              grid-i me nëntë konfigurime
results/calibration_selection.json   zgjedhja e ruajtur para testimit
results/unit_tests.txt               dalja e 27 kontrolleve Java
results/all_metrics.csv              63 simulimet historike CPU-only
results/verification.json            verifikimi i atyre 63 rasteve
src/main/java/al/grupi11/cloudsim/    kodi Java
workload/                           gjurmët PlanetLab të publikimit zyrtar
lib/                                bibliotekat e nevojshme për simulimin
vendor/                             burimet/licencat e varësive
```

Çdo dosje ekzekutimi ka `metrics.csv`, `workload_manifest.csv` me SHA-256, `initial_placement.csv`, `vm_state.csv`, `host_state.csv`, `timeseries.csv`, `migrations.csv` dhe `run.properties`. Provat e reja shtojnë `resource_state.csv` dhe `network_reservations.csv`; politika adaptive shton `decision_audit.csv`.

Grupet e reja: 20 kalibrim, 30 kryesore, 10 rrjet dhe 12 ndjeshmëri. Verifikimi kontrollon 3 710 880 gjendje burimesh dhe 13 123 rezervime rrjeti. RAM/BW nuk tejkalojnë kapacitetet në gjendjet e regjistruara, lidhjet e rezervuara nuk mbivendosen dhe SLA rikalkulohet në mënyrë të pavarur.

## Modeli i burimeve dhe rrjetit

`HistoryVm` ruan kërkesën nominale RAM/BW kur aktivizohet rezervimi. `ReservedPowerHost` e mban VM-në derisa të përfundojë puna, edhe me CPU zero; hosti i zënë konsumon idle power. `MigrationNetwork` rezervon uplink-et, ToR-at dhe core-in për rrugën e çdo migrimi. VM-ja mbetet inMigration edhe kur pret në radhë, prandaj prova e rrjetit është konservative. Nuk ka pre-copy, dirty pages, trafik paketash, energji switch-esh ose ftohjeje.

Cloudlet RAM/BW Null nuk janë gjurmë reale memoriesh. Rezervimi konstant është zgjedhje e modelit të projektit. CPU-ja vjen nga PlanetLab; çdo VM ka një cloudlet me 216000000 MI. Horizon-i është 24 orë; punët nuk kërkohet të përfundojnë brenda tij. SLATAH përdor kohën me CPU aktive, ndërsa energjia përfshin edhe hostin me VM dhe CPU zero.

## Eksperimentet historike mbahen veç

63 rastet CPU-only ruajnë supozimet e shembullit fillestar. Aty RAM/BW me UtilizationModelNull janë zero pas instancimit dhe sjellja origjinale mund të largojë VM me CPU zero. Energjia 19,8546 → 18,1213 kWh dhe ulja 8,73% i përkasin atij modeli, jo konfigurimit kryesor të ri. Versioni origjinal IQR-MC ka regjistrime të dyfishta migrimi brenda një cikli; 16 kontrollet e veçojnë këtë sjellje. Në skenarin e ri të dy politikat përdorin referencën pa dublime dhe të njëjtat burime.

Për riprodhimin e arkivit historik përdorni `run.bat legacy-demo`, `run.bat suite`, `run.bat sensitivity`, `run.bat original`, `run.bat sanity`, pastaj `python analyze.py` dhe `python verify_results.py`. Mos bashkoni këto rezultate me grupet `enh_*`. `single` është komandë për modelin historik; `reserved-single` është për modelin e ri.

`PROVENANCE.json` përshkruan versionet dhe skenarët; `SHA256SUMS.txt` lejon kontrollin e integritetit. Licencat dhe atribuimet e CloudSim/varësive janë në paketë. Ndërfaqja është shtesë e projektit mbi CloudSim dhe shërben vetëm në loopback.
