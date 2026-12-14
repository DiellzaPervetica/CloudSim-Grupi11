# Audit teknik i projektit CloudSim - Grupi 11

**Status më 14 dhjetor 2026:** gjetjet A, B dhe C u korrigjuan; 302 simulime të reja, 59 kontrolle Java dhe 11 teste Python kaluan. Raporti Word/PDF/Markdown dhe prezantimi u rifreskuan. Shihni [korrigjimet dhe rezultatet finale](TEKNIKA_E_RREGULLUAR.md). Pjesa më poshtë ruan auditin historik para korrigjimeve, datë 13 dhjetor 2026, mbi revisionin `2aa8323`; shifrat e vjetra nuk përshkruajnë implementimin aktual.

Data e auditit fillestar: 13 dhjetor 2026. Revisioni i shqyrtuar: `2aa8323`.

**Vlerësimi:** projekti përputhet mirë me temën dhe komponentët e kërkuar, kompilohet dhe riprodhon rezultatet. Megjithatë, nuk është ende plotësisht i saktë teknikisht. U konfirmuan tri probleme në konsolidim, vlerësimin e energjisë dhe mbulimin kohor të metrikave. Ato duhen korrigjuar përpara finalizimit të raportit.

Ky është audit, jo raporti akademik për dorëzim. Kodi i aplikacionit, eksperimentet e publikuara dhe dokumentet Word/PDF nuk u ndryshuan. Ekzekutimet e reja u ruajtën në dosjet e përjashtuara nga Git `results/custom_reserved_*`; skriptet dhe provat e auditit në `build/audit/`.

## 1. Kërkesat dhe përputhja

Burimi: [Lista e Projekteve - Lab. 2.pdf](<C:/Users/Pc/Desktop/Cloud_Computing/Lista e Projekteve - Lab. 2.pdf>), faqet 1 dhe 5, të lexuara dhe të inspektuara vizualisht.

Grupi 11 duhet të zgjerojë IqrMc me një politikë adaptive që përdor historikun e CPU-së, kërkesat për burime dhe konsumin e fuqisë për alokimin/migrimin e VM-ve. Synimi është ulja e energjisë, shkeljeve SLA dhe migrimeve të panevojshme. Dokumenti kërkon edhe shpjegimin e CloudSim, konfigurimet hyrëse, implementimin, arkitekturën/flowchart, analizën e rezultateve dhe përfundimet. Nuk përcakton një përqindje minimale përmirësimi ose numër minimal eksperimentesh.

| Kërkesa | Evidenca në repository | Vlerësimi |
| --- | --- | --- |
| Shembulli IqrMc dhe CloudSim | ExperimentRunner, IqrMcNoDuplicatePolicy, bibliotekat 3.0.3 | E mbuluar |
| Politikë adaptive | AdaptiveEnergyAwarePolicy, HistoryVm, AdaptiveConfig | E implementuar; dy gabime të konfirmuara më poshtë |
| CPU, RAM/BW, hosta heterogjenë | PlanetLab, HistoryVm, ReservedPowerHost | E mbuluar; RAM/BW janë rezervime sintetike konstante |
| Topologji rrjeti | MigrationNetwork, RecordingDatacenter | Model abstrakt i deklaruar, me kufizime |
| Metrika dhe krahasime | CSV, analiza Python, 15 çifte kryesore | Riprodhohen; mungon intervali fillestar i historikëve |
| Arkitekturë, flowchart dhe interpretim | dokumente/Raporti.md dhe figura | Të pranishme |
| Prezantim dhe përfundime | PPTX/PDF dhe Udhezues_prezantimi.md | Të pranishme; auditimi nuk verifikoi çdo slajd |

Versioni i përdorur ka [publikim zyrtar CloudSim 3.0.3](https://github.com/Cloudslab/cloudsim/releases/tag/cloudsim-3.0.3). Sjelljet e trashëguara u kontrolluan kundrejt burimeve Java në JAR-at vendor të projektit.

## 2. Gjetjet që kërkojnë korrigjim

Të tria klasifikohen P2: gabime konkrete të logjikës ose matjes që duhen zgjidhur përpara dorëzimit. Nuk u demonstrua prishje e ekzekutimit të skenarit standard.

### A. Hosti me VM dhe CPU zero përjashtohet nga konsolidimi

Vendndodhja: [AdaptiveEnergyAwarePolicy.java:177](src/main/java/al/grupi11/cloudsim/AdaptiveEnergyAwarePolicy.java#L177), veçanërisht kushti `u > 0` në rreshtin 186; modeli i energjisë te [ReservedPowerHost.java:27](src/main/java/al/grupi11/cloudsim/ReservedPowerHost.java#L27).

Në modelin me rezervime, një host me VM dhe CPU zero mbetet i ndezur dhe konsumon idle power. Megjithatë, metoda e trashëguar `getSwitchedOffHosts()` e konsideron të fikur kur CPU është zero. Edhe përzgjedhja adaptive e hostit nën ngarkesë kërkon CPU rreptësisht më të madhe se zero. Kështu përjashtohet një rast i vlefshëm për konsolidim dhe kursim energjie.

**Provë e ekzekutuar:** hosti kishte një VM dhe konsum idle 86 W, por `classifiedOff=true`. Dy vëzhgime me ngarkesë të ulët prodhuan zero migrime. Ndryshimi vetëm i kërkesës CPU nga 0 në 0.00001 prodhoi një konsolidim të vlefshëm.

**Korrigjimi:** në modelin me rezervime, gjendja off duhet të lidhet me mungesën e VM-ve, jo vetëm me CPU zero. Lejohen hostat e zënë me CPU zero si burime dhe destinacione, duke ruajtur cooldown, kontrollin e burimeve dhe payback. Semantika duhet harmonizuar edhe për referencën IQR-MC të përdorur në krahasim; metoda e saj e trashëguar e nënshfrytëzimit gjithashtu përjashton CPU zero.

Provat: [AuditProbe.java](build/audit/AuditProbe.java), [dalja e provës](build/audit/idle-host-probe.txt). Telemetria ekzistuese përmban hosta të zënë me CPU zero; kjo vetë nuk provon se çdo rast ka migrim të realizueshëm ose fitimprurës.

### B. Kostoja energjetike e vendosjes përdor dy gjendje të ndryshme

Vendndodhja: [AdaptiveEnergyAwarePolicy.java:123](src/main/java/al/grupi11/cloudsim/AdaptiveEnergyAwarePolicy.java#L123), rreshtat 123-126.

Vlera `current` vjen nga shfrytëzimi real i hostit përpara planifikimit. Vlera `after` përfshin edhe alokimet provizore të migrimeve të planifikuara më herët në të njëjtin cikël. Diferenca mund të numërojë përsëri fuqinë e atyre migrimeve dhe të zgjedhë destinacion me kosto marxhinale më të lartë.

**Provë e ekzekutuar:** dy hosta identikë G4, pa peshë risku ose kohëzgjatjeje në score, dhe një VM e re me ngarkesë 0.049 të kapacitetit:

| Hosti | CPU real | CPU pas alokimeve provizore | Rritja e saktë për VM-në e re | Rritja sipas kodit |
| --- | ---: | ---: | ---: | ---: |
| 0 | 0.600 | 0.649 | 0.980 W | 1.960 W |
| 2 | 0.100 | 0.100 | 1.568 W | 1.568 W |

Kodi zgjodhi hostin 2. Kjo demonstron gabimin lokal të vendimit; nuk mat efektin e tij në mesataret e 72 eksperimenteve. CloudSim origjinal përdor një model të ngjashëm të zbritjes nga gjendja reale; rezultati mbetet problem për interpretimin marxhinal të score-it adaptiv.

**Korrigjimi:** fuqia para dhe pas VM-së së re duhet llogaritur nga e njëjta gjendje provizore e alokimit, me trajtim të veçantë të kostos idle për hostin bosh.

Provat: [ScoreProbe.java](build/audit/ScoreProbe.java), [dalja e provës](build/audit/score-probe.txt).

### C. Metrikat nuk mbulojnë intervalin e parë prej rreth pesë minutash

Vendndodhja: [ExperimentRunner.java:245](src/main/java/al/grupi11/cloudsim/ExperimentRunner.java#L245) dhe rreshtat 256-262; pjesëtimi i `mean_active_hosts` në rreshtin 154. Planifikimi fillestar: [RecordingDatacenter.java:69](src/main/java/al/grupi11/cloudsim/RecordingDatacenter.java#L69).

Në të 72 rastet enhanced, historikët VM/host fillojnë në **300.1 s**. Integrimi i SLA-së fillon aty, ndërsa energjia përfshin intervalin fillestar dhe mesatarja e hostave aktivë pjesëtohet me 86400 s. Kontrolli i fundit 86400 s nuk zbulon mungesën e fillimit.

Shembull: rreshti i parë i [vm_state.csv](results/enh_main_20110303_s11_adaptive/vm_state.csv) dhe [host_state.csv](results/enh_main_20110303_s11_adaptive/host_state.csv) ka kohën 300.100000. Rreshti i parë i timeseries në të njëjtën kohë tashmë përmban 0.605102701888 kWh.

**Korrigjimi:** regjistrohet gjendja fillestare pas dorëzimit të cloudlets, përpara intervalit të parë, me një kufi të qartë vëzhgimi. Alternativisht përcaktohet shprehimisht warm-up dhe përdoret i njëjti interval për të gjitha metrikat. Vlerat e 300.1 s nuk duhen kopjuar mbrapsht si të ishin matje fillestare. Shtohet kontroll i fillimit, fundit dhe mbulimit kohor.

## 3. Dobësi e verifikimit dhe kufizime të modelit

**Kontrolli i energjisë kërkon forcim.** `verify_results.py` kontrollon rritjen monotone dhe barazinë e totalit në timeseries me metrics. Të dyja vlerat rrjedhin nga i njëjti `dc.getPower()`. Kjo verifikon konsistencën e eksporteve, jo në mënyrë të pavarur integrimin e energjisë. Përmirësimi i duhur është telemetri per-host për fuqinë, on/off dhe intervalet, plus raste me rezultate të llogaritshme për host bosh, host idle, ndezje dhe zbrazje gjatë migrimit.

Këto janë kufizime të deklaruara tashmë në raport, jo gabime të fshehura:

- Bandwidth-i i rezervuar i VM-ve dhe rrjeti i migrimeve kontrollohen veçmas. Në një rast të ruajtur, hosti ka 600000 Kbit/s rezervime VM dhe 500000 Kbit/s migrim kundrejt kapacitetit nominal 1000000 Kbit/s. Modeli nuk mund të interpretohet si garanci që trafiku i përbashkët qëndron nën kapacitetin fizik. Për model më realist duhen buxhete të ndara brenda totalit ose një menaxhues i përbashkët.
- Lejohet një migrim për lidhje në të njëjtën kohë; VM penalizohet edhe kur migrimi pret në radhë. Nuk simulohet pre-copy, dirty pages ose trafik paketash. Përfitimi me core 50 Mbit/s mbetet i kushtëzuar nga këto supozime.
- RAM/BW janë rezervime nominale konstante, jo gjurmë reale të memories dhe trafikut. Energjia nuk përfshin ftohjen dhe switch-et.
- Pesë farat për ditë mund të përdorin gjurmë që mbivendosen; 15 çiftet nuk janë 15 ditë të pavarura. Vetëm tri ditë janë ditë testimi.
- `risk0` është kontroll riprodhimi, sepse kalibrimi zgjodhi risk 0. Nuk dëshmon kontribut të komponentit risk.

Në `analyze_enhanced.py`, tekstet për ndarjen train/test dhe `unit_checks:27` shkruhen si metadatë pa u ekzekutuar vetë ato kontrolle në atë skript. Në këtë audit ndarja u inspektua dhe 27 kontrollet u ekzekutuan veçmas. Për përdorim të ardhshëm, gjenerimi i statusit duhet të lidhet me kontrolle reale.

## 4. Verifikimet e kryera

| Kontrolli | Rezultati dhe kufiri |
| --- | --- |
| Kompilim dhe `run.bat test` në JDK 17 | PASS, 9 kontrolle numerike dhe 18 vendimesh/burimesh/rrjeti |
| Verifikimi i 72 rezultateve enhanced të ruajtura | PASS për kontrollet ekzistuese të integrimit SLA, burimeve, migrimeve dhe çifteve; nuk përjashton gjetjet e këtij auditi |
| Gjendje burimesh të kontrolluara | 3 710 880 |
| Rezervime rrjeti të kontrolluara | 13 123; asnjë migrim i pambyllur në fund |
| Riekzekutim përmes API-së së dashboard-it | Dy simulime të reja: dita 20110303, fara 11, referenca dhe adaptivi |
| Krahasimi me rezultatet e publikuara | Metrikat përputhen; tetë CSV për secilën politikë janë identike byte për byte |
| API dhe skedarët e ndërfaqes | Health/data/status, HTML/JS/CSS dhe lidhjet PDF funksionojnë; ekzekutimi paralel ktheu 409; origin i jashtëm u refuzua |
| SHA-256 | Të 6 046 hyrjet e manifestit përputhen |
| Prova shtesë të algoritmit | Dy raste të izoluara riprodhuan gjetjet A dhe B |

Nuk u riekzekutuan nga fillimi të 72 simulimet, nuk u rihap vizualisht ndërfaqja dhe nuk u rigjeneruan grafikët. 63 eksperimentet historike CPU-only nuk iu nënshtruan sërish auditimit të plotë të metrikave. Në Python-in lokal mungonte matplotlib; verifikimet numerike u kryen pa funksionin e grafikëve. Këto kufizime nuk penguan kontrollet e raportuara më sipër.

Evidenca: [verification.json](build/audit/verification.json), [integration.json](build/audit/integration.json), [skripti i verifikimit](build/audit/verify_audit.py), [skripti i integrimit](build/audit/integration_audit.py).

## 5. Çfarë tregojnë rezultatet aktuale

| Metrika kryesore | IQR-MC pa dublime | Adaptivi | Ndryshimi |
| --- | ---: | ---: | ---: |
| Energji mesatare | 91.0640 kWh | 96.3964 kWh | Rritje 5.86% |
| Migrime mesatare | 315.73 | 76.73 | Ulje 75.70% |
| Mungesa CPU | 0.25925% | 0.04052% | Ulje 84.37% |

Këto janë shifrat aktuale të riprodhueshme, përpara korrigjimeve. Ato tregojnë kompromis energji/SLA, jo realizim të plotë të synimit të uljes së energjisë në skenarin kryesor. Raporti aktual e pranon këtë drejt. Kursimi 24.93% me core 50 Mbit/s nuk duhet përgjithësuar për konfigurimin kryesor.

Nuk ka bazë të premtohet që korrigjimet do ta kthejnë automatikisht energjinë në përmirësim. Efekti përcaktohet vetëm pas rikalibrimit dhe testimit të ndarë.

## 6. Rendi i rekomanduar i përfundimit

1. Harmonizimi i semantikës off/idle të hostave dhe korrigjimi i konsolidimit me CPU zero.
2. Korrigjimi i fuqisë marxhinale gjatë alokimeve provizore.
3. Regjistrimi i gjendjes fillestare dhe përdorimi i një intervali të njëjtë matjeje.
4. Shtimi i testeve që kapin këto tri raste dhe i një kontrolli të pavarur të energjisë.
5. Rikalibrimi vetëm në ditën e trajnimit; pastaj riekzekutimi i 72 rasteve, analiza dhe krahasimi me arkivin. Ndryshimi i parametrave sipas rezultateve të testit do të kërkonte të dhëna të tjera testimi.
6. Përditësimi i shifrave dhe interpretimit në README, raport, figura dhe prezantim; më pas rigjenerimi i kontrolleve të integritetit.

## 7. Dokumentimi sipas Lab 1

Modeli [Dokumentimi_Grupi_11_Iris_Flower_Classification_.docx](<C:/Users/Pc/Desktop/Cloud_Computing/Dokumentimi_Grupi_11_Iris_Flower_Classification_.docx>) është i përshtatshëm për këtë projekt. U lexua struktura dhe formatimi OOXML; nuk u bë verifikim i plotë vizual i të gjitha faqeve të këtij DOCX.

Struktura që duhet ruajtur: kopertina institucionale, përmbajtja, abstrakti/fjalët kyçe, I Përshkrimi i problemit, II Teknologjitë e përdorura, III Implementimi dhe zhvillimi, IV Përfundimet, V Referencat. Dokumenti përdor Times New Roman, trup kryesisht 12 pt, hierarki titujsh, tekst të justifikuar, hapësirë 1.5, figura/tabela të emërtuara dhe citime numerike.

Raporti ekzistues i Lab 2 tashmë e ndjek këtë strukturë. Nevojitet përditësim i argumentimit dhe provave pas korrigjimeve teknike, jo rishkrim nga zero. Kontrolli i përzgjedhur i raportit PDF aktual (abstrakt, rezultate dhe përfundime) nuk gjeti mospërputhje me shifrat e publikuara. Vlerësimi maksimal i Lab 1 është kontekst i dhënë nga përdoruesi, jo garanci për notën e Lab 2.
