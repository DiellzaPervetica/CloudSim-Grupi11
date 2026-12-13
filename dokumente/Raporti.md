# Abstrakti

Ky punim zhvillon dhe vlerëson një algoritëm adaptiv për alokimin dhe migrimin e makinave virtuale në CloudSim 3.0.3, duke zgjeruar shembullin IqrMc të caktuar për Grupin 11. Problemi është të menaxhohen 120 VM në 80 hosta heterogjenë gjatë 24 orëve, duke balancuar energjinë, përmbushjen e kërkesës për CPU dhe migrimet. Zgjidhja përdor historikun e ngarkesës, pragun IQR, përzgjedhjen MC, periudhën e pritjes pas migrimit dhe testin e përfitimit të konsolidimit. Eksperimentet kryesore rezervojnë realisht RAM-in dhe bandwidth-in e çdo VM-je dhe modelojnë dy rack-e me lidhje të rezervuara për migrime. Nëntë konfigurime kalibrohen në një ditë të veçantë, ndërsa krahasimi përfundimtar përdor tri ditë të tjera me nga pesë fara. Në këto 15 çifte, algoritmi adaptiv ul migrimet mesatare nga 315,73 në 76,73 dhe mungesën e CPU-së nga 0,25925% në 0,04052%, por energjia rritet nga 91,0640 në 96,3964 kWh. Në provën me core 50 Mbit/s, ai përdor më pak energji se referenca. Rezultati mbështet një kompromis të matshëm energji–cilësi shërbimi, jo pretendimin për përmirësim universal. Paketa përmban kodin Java, 72 ekzekutime të reja të verifikuara, 63 ekzekutime historike për krahasim metodologjik, raporte CSV dhe ndërfaqe lokale për demonstrim.

Fjalë kyçe: CloudSim, IqrMc, IQR, Maximum Correlation, konsolidim i VM-ve, energji, SLA, RAM, migrim, PlanetLab.

# I. Përshkrimi i problemit

## 1.1 Konteksti i projektit

Menaxhimi i burimeve në cloud synon të ndajë kapacitetin llogaritës sipas kërkesës. Përkufizimi i NIST-it përfshin burime të përbashkëta dhe furnizim sipas nevojës [1]. Ky projekt studion vendosjen e VM-ve në hosta: sa hosta duhet të mbeten të ndezur, kur duhet zhvendosur një VM dhe cili destinacion i plotëson kërkesat e saj.

Detyra e Grupit 11 është shembulli IqrMc: një qendër heterogjene që përdor Interquartile Range për zbulimin e mbingarkesës dhe Maximum Correlation për zgjedhjen e VM-së. Brenda tij kërkohet një Adaptive Energy-Aware VM Allocation Algorithm. Implementimi këtu quhet AEA-IQR-MC. Shembulli dhe motori i simulimit merren nga CloudSim; logjika shtesë zhvillohet në Java [2], [3].

Konsolidimi mund të kursejë energji duke liruar hosta, por migrimet shkaktojnë degradim të përkohshëm dhe ngarkesë në rrjet. Literatura e trajton si problem me objektiva konkurrues [4], [5]. Prandaj rezultatet raportohen për secilën metrikë veçmas; ulja e migrimeve nuk interpretohet automatikisht si ulje e energjisë.

## 1.2 Qëllimi dhe objektivat

Qëllimi është të ndërtohet një krahasim i riprodhueshëm mes IQR-MC dhe politikës adaptive. Objektivat janë:

- të përshkruhen CloudSim dhe komponentët që përdoren në shembull;
- të specifikohen hyrjet për datacenter, hosta, VM, cloudlets dhe rrjet;
- të implementohet politika adaptive duke përdorur vetëm të kaluarën dhe gjendjen aktuale;
- të kontrollohen kufijtë e RAM-it, bandwidth-it dhe kapacitetit të destinacionit;
- të modelohet arkitektura dhe rrjedha e vendimeve;
- të maten energjia, migrimet, mungesa e CPU-së, SLATAH, PDM dhe SLAV;
- të interpretohen përmirësimet dhe kostot, me teste dhe skedarë që lejojnë verifikim.

## 1.3 Pyetjet e analizës

1. A ul politika adaptive migrimet dhe mungesën e CPU-së në të njëjtat ngarkesa?
2. Çfarë kostoje energjetike ka mbajtja e më shumë hostave aktivë?
3. Si ndryshon krahasimi kur core-i i rrjetit bëhet pengesë për migrimet?
4. A ndryshojnë përfundimet kur RAM/BW rezervohen realisht, krahasuar me shembullin CPU-only?
5. Cilat pjesë të algoritmit mbështeten nga provat dhe cilat kërkojnë studim më të gjerë?

## 1.4 Kriteret e suksesit dhe kufijtë e fushëveprimit

Suksesi teknik kërkon krijimin e të gjitha VM-ve, të njëjtat hyrje në çdo çift, kohëzgjatje të përbashkët 86400 s, mungesë tejkalimi RAM/BW, migrime të vlefshme dhe metrika që rikalkulohen nga historikët. Suksesi eksperimental është të shpjegohet kompromisi i matur. Nuk vendoset si kusht që çdo metrikë të përmirësohet në çdo rast.

Ky është simulim lokal. VM-të janë objekte Java që përfaqësojnë makina virtuale; nuk hapen sisteme operative reale. Microsoft Azure dhe Docker nuk janë të nevojshëm për këtë detyrë. VS Code shërben si editor, JDK për kompilim/ekzekutim dhe shfletuesi për ndërfaqen demonstrative.

# II. Teknologjitë e përdorura

## 2.1 Simulatori CloudSim

CloudSim është një toolkit për modelimin dhe eksperimentimin me infrastruktura cloud dhe politika të alokimit [2]. Simulimi ecën përmes ngjarjeve me kohë virtuale. Kjo lejon që shumë orë të një qendre të modeluar të ekzekutohen në pak sekonda, në varësi të kompjuterit dhe madhësisë së eksperimentit.

Përdoret versioni 3.0.3 nga publikimi zyrtar, sepse përmban shembullin IqrMc dhe paketën power të detyrës [3]. Zgjedhja shërben për përputhje me shembullin, jo si pretendim se është versioni më i ri. Bibliotekat përfshihen lokalisht; kodi kompilohet me JDK 8 ose më të ri. Ekzekutimet e dorëzuara janë bërë me Temurin OpenJDK 8u514-b01.

## 2.2 Komponentët dhe funksionet kryesore

Tabela 1. Komponentët e përdorur në CloudSim dhe roli i tyre.

| Komponenti | Roli në këtë projekt |
| --- | --- |
| CloudSim / SimEntity / SimEvent | Inicializojnë motorin dhe renditin ngjarjet në kohën e simuluar. |
| DatacenterBroker | Dorëzon VM-të dhe cloudlets dhe lidh secilën punë me VM-në e saj. |
| PowerDatacenter | Përditëson ngarkesën, energjinë dhe ngjarjet e migrimit. |
| PowerHostUtilizationHistory | Mban CPU, RAM, bandwidth dhe historikun e hostit. |
| PowerVm / HistoryVm | Përfaqëson kapacitetin e VM-së dhe ekspozon historikun e CPU-së. |
| Cloudlet | Përfaqëson punën që ekzekutohet në një VM. |
| VmAllocationPolicy | Zgjedh hostin dhe propozon migrime. |
| VmSelectionPolicy | Zgjedh VM-në nga një host i mbingarkuar. |
| VmScheduler / CloudletScheduler | Ndajnë CPU-në mes VM-ve dhe brenda një VM-je. |
| RamProvisioner / BwProvisioner | Kontrollojnë dhe rezervojnë RAM/BW për VM-të. |
| PowerModelSpecPower | Kthen shfrytëzimin e CPU-së në fuqi sipas pikave të modelit. |

Këto role bazohen në modelin e CloudSim dhe klasat e publikimit të përdorur [2], [3]. Shtesat e projektit përshkruhen në kapitullin III, që të dallohet kontributi nga infrastruktura ekzistuese.

## 2.3 IQR dhe Maximum Correlation

IQR është diferenca Q3 − Q1 e historikut të shfrytëzimit të hostit. Referenca përdor pragun U = 1 − 1,5 × IQR dhe prag statik 0,70 kur historiku nuk mjafton. MC zgjedh VM-në me koeficientin më të lartë R² të regresionit të shumëfishtë të historive të CPU-së; nuk është thjesht Pearson correlation mes dy VM-ve. Kur regresioni nuk është i zbatueshëm, përdoret Minimum Migration Time [4].

CloudSim përdor Apache Commons Math për regresionin OLS. Dokumentacioni i Apache përshkruan vlerësimin e koeficientëve me least squares [6]. Në paketën e këtij projekti biblioteka është commons-math3-3.2.jar. Politika adaptive ruan MC, duke kufizuar kandidatët sipas cooldown-it dhe gjendjes së migrimit.

## 2.4 Ngarkesa PlanetLab dhe përgatitja e të dhënave

PlanetLab/CoMon siguron historikë monitorimi të ngarkesës [7]. Përdoren skedarët që shpërndahen me CloudSim 3.0.3, pa i paraqitur si matje të mbledhura nga grupi. Çdo skedar jep shfrytëzimin e CPU-së në përqindje; për 24 orë përdoren 288 mostra me interval 300 s. Kontrollohet që secila nga këto mostra të jetë në [0,100]. Interpolimi ndërmjet mostrave kryhet nga UtilizationModelPlanetLabInMemory i CloudSim.

Data 20110322 përdoret vetëm për kalibrim. Datat 20110303, 20110306 dhe 20110309 përdoren për vlerësimin kryesor. Për secilën farë, lista e skedarëve renditet dhe përzihet me java.util.Random; përzgjidhen 120 gjurmë dhe caktohen në të njëjtat VM për të dy politikat. Fara ndryshon nënmostrën dhe caktimin, jo një proces të fshehtë rastësor të simulatorit. Manifesti ruan emrin dhe SHA-256 e çdo gjurme.

## 2.5 Modelet e fuqisë

Hostat përdorin HP ProLiant ML110 G4 dhe G5, si shembulli power. Pikat përkatëse SPECpower tregojnë se fuqia në idle është e konsiderueshme ndaj fuqisë në ngarkesë të plotë [8], [9]. Kjo përputhet me arsyetimin e energy-proportional computing: ulja e CPU-së nuk ul domosdoshmërisht fuqinë në të njëjtën përqindje [10].

Tabela 2. Fuqia që përdoret nga modelet e CloudSim, në watt.

| CPU (%) | 0 | 10 | 20 | 30 | 40 | 50 | 60 | 70 | 80 | 90 | 100 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| G4 (W) | 86 | 89,4 | 92,6 | 96 | 99,5 | 102 | 106 | 108 | 112 | 114 | 117 |
| G5 (W) | 93,7 | 97 | 101 | 105 | 110 | 116 | 121 | 125 | 129 | 133 | 135 |

Burimi: pikat e klasave PowerModelSpecPower të publikimit 3.0.3, të verifikuara kundrejt rezultateve përkatëse SPEC [3], [8], [9]. Interpolimi ndërmjet pikave është linear. Në eksperimentet e reja, hosti me VM mbetet i ndezur edhe kur CPU-ja është zero; hosti pa VM konsiderohet i fikur. Nuk përfshihet energjia e ftohjes, switch-eve ose nisjes së serverit.

# III. Implementimi dhe zhvillimi

## 3.1 Arkitektura e problemit

Broker-i krijon 120 VM dhe 120 cloudlets. Një datacenter përmban 80 hosta, të ndarë në dy rack-e logjike. Çdo 300 s përditësohet CPU-ja, regjistrohet energjia dhe politika propozon migrime. Për çdo migrim rezervohet rruga dhe planifikohet ngjarja e përfundimit. Rezultatet ruhen si CSV dhe rishfaqen në ndërfaqen lokale.

![Arkitektura logjike](figura/enhanced_architecture.png)

Figura 1. Arkitektura e simulatorit dhe topologjia e dy rack-eve. Diagram i projektit; lidhjet përfaqësojnë modelin e implementuar në MigrationNetwork.java.

## 3.2 Hyrjet: datacenter dhe hosta

Tabela 3. Konfigurimi i datacenter-it dhe hostave për eksperimentet e reja.

| Parametri | Vlera |
| --- | --- |
| Datacenter / broker | 1 / 1 |
| Arkitektura / OS / VMM | x86 / Linux / Xen |
| Hostat | 80; 40 G4 dhe 40 G5, të alternuar sipas ID-së |
| CPU për host G4 | 2 PE × 1860 MIPS = 3720 MIPS |
| CPU për host G5 | 2 PE × 2660 MIPS = 5320 MIPS |
| RAM për host | 4096 MB, rezervim pa tejkalim |
| Bandwidth për host | 1 000 000 kbit/s = 1 Gbit/s |
| Storage për host | 1 000 000 MB sipas konstantës së shembullit |
| Scheduler CPU | VmSchedulerTimeSharedOverSubscription |
| Kohëzgjatja / intervali | 86400 s / 300 s |
| Kosto CPU / RAM / storage / BW | 3,0 / 0,05 / 0,001 / 0,0; metadata të Helper-it |
| Zona kohore e datacenter-it | 10,0, metadata e shembullit; nuk ndikon në metrikat këtu |

MIPS do të thotë miliona instruksione në sekondë. CPU mund të jetë përkohësisht e mbingarkuar nga scheduler-i, që të matet degradimi. RAM dhe BW janë kufizime të forta: të dy politikat përdorin të njëjtin provisioner dhe të njëjtat VM me kërkesë të plotë të rezervuar. Kostoja monetare nuk është objekt i eksperimentit dhe nuk raportohet si faturë reale.

## 3.3 Hyrjet: VM dhe cloudlets

Tabela 4. Katër profilet e VM-ve; secili ka 30 instanca.

| Profili | PE | MIPS | RAM (MB) | BW (kbit/s) | Storage (MB) |
| --- | --- | --- | --- | --- | --- |
| VM 0–29 | 1 | 2500 | 870 | 100000 | 2500 |
| VM 30–59 | 1 | 2000 | 1740 | 100000 | 2500 |
| VM 60–89 | 1 | 1000 | 1740 | 100000 | 2500 |
| VM 90–119 | 1 | 500 | 613 | 100000 | 2500 |

Çdo cloudlet ka 216000000 MI, 1 PE dhe madhësi hyrëse/dalëse 300 byte, sipas konstantave të shembullit. Çdo cloudlet lidhet me VM-në me të njëjtin ID dhe përdor CloudletSchedulerDynamicWorkload. Horizon-i është 24 orë, jo përfundimi i të gjitha punëve; zero cloudlets të përfunduara brenda këtij horizonti nuk do të thotë dështim i simulimit.

CPU-ja ndryshon sipas PlanetLab. Modelet RAM/BW të cloudlet-it mbeten Null, por në eksperimentet kryesore HistoryVm.getCurrentRequestedRam() dhe getCurrentRequestedBw() kthejnë madhësinë e plotë nominale. Kjo është rezervim konstant i projektit, jo gjurmë e matur e RAM-it. Kodi nuk pretendon se dataset-i përmban matje RAM/BW.

## 3.4 Rrjeti dhe modeli i migrimit

Rack 0 përmban hostat 0–39; Rack 1 hostat 40–79. Secili host ka uplink 1 Gbit/s; 50% e tij lihet për migrim, si supozimi i shembullit power. Çdo ToR ka kapacitet 10 Gbit/s. Core-i është 10 Gbit/s në eksperimentin kryesor dhe 50 Mbit/s në provën e kufizimit. Një vonesë fikse prej 1 ms shtohet për rrugën. Të dy politikat përdorin të njëjtën topologji.

Rruga rezervon uplink-un e burimit, uplink-un e destinacionit dhe ToR-in përkatës; në migrimin ndërmjet rack-eve rezervohen të dy ToR-at dhe core-i. Fillimi është maksimumi i kohës aktuale dhe kohës kur çdo lidhje e rrugës lirohet. Përfundimi është fillimi + RAM_MB × 8000 / bandwidth_kbit_s + 0,001 s. Lidhjet lejojnë nga një migrim në të njëjtën kohë; rrugët pa lidhje të përbashkëta mund të punojnë paralelisht. Regjistri network_reservations.csv lejon kontrollin e çdo intervali.

Live migration në sisteme reale përfshin kopjim gjendjeje dhe kompromis mes kohës totale dhe downtime-it [11]. Këtu përdoret abstraksion i rezervimit të lidhjeve, pa paketa, dirty pages ose pre-copy. VM-ja mban gjendjen inMigration edhe kur pret në radhë; kështu penaliteti i CloudSim përfshin pritjen. Ky është supozim konservativ i eksperimentit dhe shpjegon ndjeshmërinë e referencës ndaj core-it të ngadalshëm.

Rezervimi serial i një lidhjeje nuk përfaqëson ndarje optimale të bandwidth-it mes shumë flukseve. Energjia e rrjetit nuk llogaritet. Gjithashtu, BW i rezervuar nominal për VM dhe kapaciteti i migrimit janë dy shtresa modelimi; nuk ka trafik aplikativ me paketa që të konkurrojë drejtpërdrejt me migrimet.

## 3.5 Algoritmi Adaptive Energy-Aware

Parashikimi përdor maksimumi 12 mostra të kaluara, me mostrën më të re në indeksin zero. EWMA llogaritet nga më e vjetra te më e reja, me α = 0,4. EWMA u jep peshë më të madhe vlerave të fundit [12]; α = 0,4 është zgjedhje e këtij projekti, jo parametër i rekomanduar posaçërisht nga NIST.

Formula e parashikimit është: u_par = clamp(max(u_aktual, EWMA + 0,5 × max(0, u0 − u1)), 0, 1). Me më pak se dy mostra përdoret ngarkesa aktuale. Në fillim të instancimit përdoret kërkesa fillestare e VM-së. Nuk lexohen mostra të ardhshme. Ngarkesa e parashikuar e hostit është shuma e MIPS-ve të parashikuara të VM-ve, pjesëtuar me kapacitetin MIPS të hostit.

Pragu i sipërm është U = clamp(1 − 1,5 × IQR, 0,65, 0,90), me fallback 0,70. Kur kërkesa e parashikuar kalon U, MC zgjedh një VM që nuk është tashmë në migrim dhe i ka përfunduar cooldown-i. Pas kalibrimit, cooldown është 1800 s. Nëse kërkesa aktuale e hostit kalon 100%, lejohet anashkalimi i cooldown-it, që pritja të mos pengojë reagimin ndaj emergjencës.

Destinacioni duhet të kalojë Host.isSuitableForVm për CPU, RAM dhe BW, të mos jetë në listën e përjashtimit dhe të mbetet nën pragun e parashikuar pas vendosjes. Nga kandidatët merret ai me score minimal:

score = ΔP / Pmax + w_r × (u_pas / U)^4 + 0,05 × t_migrimit / 300.

ΔP është rritja e fuqisë së modeluar; për një host bosh shtohet edhe fuqia idle. Kohëzgjatja e pritshme përdor bandwidth-in më të ngushtë mes dy uplink-eve dhe, për rrugë ndërmjet rack-eve, core-it. Ajo është kufi i poshtëm pa kohën e radhës. Në rrjetin kryesor me uplink-e të njëjta, termi kohor shpesh është konstant mes kandidatëve. Në core-in 50 Mbit/s ai mund të dallojë një rrugë brenda rack-ut nga një rrugë ndërmjet rack-eve.

Kalibrimi zgjodhi w_r = 0. Kjo do të thotë se termi i butë i riskut çaktivizohet në konfigurimin final, ndërsa kufiri i fortë i pragut mbetet aktiv. Kodi ruan peshën si parametër për provat dhe nuk pretendon se 0,20 është optimale.

Për konsolidim, hosti duhet të ketë ngarkesë të parashikuar nën 0,40 për dy vëzhgime radhazi, pa VM në migrim dhe me të gjitha VM-të jashtë cooldown-it. Destinacionet e migrimeve për mbingarkesë nuk mund të bëhen burime konsolidimi në të njëjtin cikël. Konsolidimi pranohet vetëm kur të gjitha VM-të vendosen dhe:

(P_burim − shuma e rritjeve të fuqisë në destinacione) × 1800 > shuma e 2 × Pmax_dest × t_migrimit.

Ana e djathtë është vlerësim ndihmës i kostos së migrimit në joule, jo matje fizike. Ajo përdoret vetëm për vendim dhe nuk i shtohet energjisë së integruar, duke shmangur numërimin e dyfishtë. Nëse një VM nuk ka destinacion ose testi i përfitimit dështon, vendosjet e përkohshme anulohen. Gjendja reale rikthehet para ekzekutimit të ngjarjeve.

![Rrjedha e algoritmit](figura/enhanced_flow.png)

Figura 2. Rrjedha e algoritmit me parametrat e zgjedhur nga kalibrimi. Në mungesë destinacioni, sistemi ruan gjendjen dhe e rivlerëson në ciklin tjetër.

## 3.6 Organizimi i kodit dhe përputhja me modelin

Tabela 5. Përgjegjësitë e skedarëve Java të projektit.

| Skedari | Përgjegjësia |
| --- | --- |
| ExperimentRunner.java | Ndërton hyrjet, nis simulimin dhe eksporton historikët/metrikat. |
| EnhancedExperiments.java | Ndan kalibrimin nga testimi dhe ekzekuton 72 rastet e reja. |
| AdaptiveConfig.java | Mban parametrat e politikës dhe bandwidth-in e core-it. |
| AdaptiveEnergyAwarePolicy.java | Parashikimi, pragu, MC me cooldown, score, konsolidimi dhe auditi. |
| IqrMcNoDuplicatePolicy.java | Referenca IQR-MC me mbrojtje nga planifikimi i dyfishtë brenda një cikli. |
| HistoryVm.java | Historiku i CPU-së dhe rezervimi i plotë RAM/BW kur aktivizohet. |
| ReservedPowerHost.java | Nuk largon VM-të vetëm pse CPU-ja bëhet zero; integron idle power. |
| RecordingDatacenter.java | Telemetria, mbyllja në 24 orë dhe ngjarjet e rrjetit të migrimit. |
| MigrationNetwork.java | Rezervimet e lidhjeve dhe kohët e migrimit. |
| SelfTest.java / DecisionTests.java | 9 kontrolle numerike dhe 18 kontrolle vendimmarrjeje/burimesh/rrjeti. |
| DashboardServer.java | Shërben ndërfaqen në localhost dhe nis CloudSim në procese Java. |

Për të mos ngatërruar RAM-in nominal me kërkesën dinamike, kodi përdor këtë kusht në HistoryVm. Fragmenti është marrë drejtpërdrejt nga skedari i dorëzuar:

```java
@Override public int getCurrentRequestedRam() {
    return reserveResources ? getRam() : super.getCurrentRequestedRam();
}
@Override public long getCurrentRequestedBw() {
    return reserveResources ? getBw() : super.getCurrentRequestedBw();
}
```

Në modelin e ri, ReservedPowerHost e konsideron të përfunduar një VM vetëm kur scheduler-i nuk ka cloudlet në ekzekutim. Sjellja origjinale që e largon VM-në kur kërkesa e çastit për CPU është zero ruhet vetëm në eksperimentet historike. Kjo korrigjon humbjen e VM-ve të përkohësisht pangarkuara dhe lirimin e parakohshëm të RAM-it.

Scheduler-at e CPU-së, motori i ngjarjeve, historikët dhe pikat e fuqisë mbeten të CloudSim. Ndryshojnë shprehimisht rezervimi RAM/BW, kushti i jetëgjatësisë së VM-së, energjia idle e hostit të zënë dhe vonesa e migrimit në modelin e ri. Metoda updateCloudletProcessing e RecordingDatacenter përshtat kodin GPL të PowerDatacenter me atribuim në burim.

Kompleksiteti praktik varet nga numri i kandidatëve për migrim V, hostave H dhe kandidatëve lokalë k për regresion. Kërkimi i destinacioneve kryen deri në V × H prova; MC kërkon regresione dhe nuk duhet reduktuar në një kontroll konstant. RAM-i i rezervuar mund të kufizojë numrin e VM-ve për host në eksperimentet e reja, por kjo nuk vlen për modelin historik CPU-only. Nuk pretendohet kufi teorik i plotë për kompleksitetin e klasave prind të CloudSim.

## 3.7 Protokolli eksperimental dhe kalibrimi

Eksperimentet e reja ndahen në 20 ekzekutime kalibrimi, 30 ekzekutime kryesore, 10 ekzekutime rrjeti dhe 12 prova ndjeshmërie. Gjithsej janë 72. Çdo ekzekutim zgjat 24 orë të simuluara. Fiksimi i parametrave ndodh para ditëve të testimit; calibration_selection.json ruan konfigurimin e zgjedhur dhe funksionin e vlerësimit.

Në kalibrim përdoren dita 20110322 dhe farat 11, 22. Grid-i ka cooldown ∈ {0, 900, 1800} s dhe w_r ∈ {0, 0,20, 0,40}: 9 konfigurime × 2 fara = 18 ekzekutime adaptive dhe 2 ekzekutime reference. Objektivi është J = E/E_ref + 0,05 × M/M_ref + 100 × CPU_deficit, duke përdorur mesataret e kalibrimit. Për barazi merret konfigurimi i parë në rendin e fiksuar të grid-it. Peshat shprehin preferencë inxhinierike, jo çmim ekonomik ose optimum të provuar.

Tabela 6. Nëntë konfigurimet e kalibrimit; E dhe M janë mesatare të dy farave.

| Pritja (s) | w_r | E (kWh) | M | CPU (%) | J |
| --- | --- | --- | --- | --- | --- |
| 0 | 0.00 | 89,357 | 191,5 | 0,10230 | 1,10739 |
| 900 | 0.00 | 96,944 | 73,5 | 0,02365 | 1,10024 |
| 1800 | 0.00 | 95,848 | 74,0 | 0,02388 | 1,08844 |
| 0 | 0.20 | 93,366 | 175,5 | 0,07932 | 1,12697 |
| 900 | 0.20 | 99,458 | 75,5 | 0,02576 | 1,13028 |
| 1800 | 0.20 | 99,436 | 76,0 | 0,02645 | 1,13079 |
| 0 | 0.40 | 93,729 | 183,5 | 0,07760 | 1,13007 |
| 900 | 0.40 | 99,401 | 78,5 | 0,02786 | 1,13206 |
| 1800 | 0.40 | 99,394 | 78,5 | 0,02815 | 1,13227 |

U zgjodh cooldown 1800 s dhe w_r = 0, me J = 1,088439. Parametrat α = 0,4, dritarja 12, pragu i ulët 0,40, dy ciklet, pesha kohore 0,05 dhe horizonti 1800 s nuk pretendohet se janë optimizuar globalisht. Provat shtesë matin horizontin 900/3600 s, pragun e ulët 0,60, mungesën e parashikimit dhe cooldown-in zero.

Eksperimentet kryesore përdorin ditët 20110303, 20110306, 20110309 dhe farat 11, 22, 33, 44, 55, pra 15 çifte. Të dy politikat kanë manifest dhe vendosje fillestare identike. Referenca kryesore është IQR-MC pa dublime; versioni origjinal ruhet në 63 rastet historike. Korrigjimi rezervon destinacionet e fazës së mbingarkesës, pa ndryshuar formulën IQR ose MC.

## 3.8 Përkufizimi dhe njësitë e metrikave

Tabela 7. Metrikat e llogaritura nga historikët e simulatorit.

| Metrika | Përkufizimi |
| --- | --- |
| Energjia E | Integrali i fuqisë së hostave; joule / 3 600 000 = kWh. |
| Migrimet M | Ngjarjet e migrimit të nisura; plotësohen me numrin e përfunduar dhe të mbetur në horizont. |
| Mungesa e CPU-së | max(0, ∫R dt − ∫A dt) / ∫R dt, ku R është kërkesa dhe A alokimi i CPU-së. |
| SLATAH | Koha e hostave me CPU aktive dhe A + 10⁻⁶ < R, pjesëtuar me kohën totale të hostave me CPU aktive. |
| PDM | ∫max(0,R−A)dt gjatë inMigration, pjesëtuar me ∫Rdt të të gjitha VM-ve. |
| SLAV | SLATAH × PDM. |
| ESV | E × SLAV; tregues i përbashkët, jo energji fizike shtesë. |
| Hosta aktivë mesatarë | Koha e hostave me CPU aktive / 86400 s. |

SLATAH, PDM dhe produkti i tyre ndjekin familjen e metrikave të literaturës së konsolidimit [4]. Këtu raportohen formulat e sakta të implementimit, përfshirë tolerancën numerike. SLA është proxy i kapacitetit të CPU-së, jo kontratë biznesi ose vonesë e matur e aplikacionit. RAM/BW trajtohen si kufizime, jo si shkelje SLA të veçanta.

Integrimi përdor kohëzgjatjen reale të secilit interval ndërmjet ngjarjeve; nuk bën mesatare të thjeshtë të mostrave. Matjet përfundojnë në të njëjtin 86400 s për çdo politikë. Kodi Python rikalkulon metrikat nga vm_state.csv dhe host_state.csv, pa u mbështetur vetëm te përmbledhja e Java-s. Host me RAM të rezervuar dhe CPU zero konsumon idle power, por nuk hyn në emëruesin e SLATAH derisa CPU-ja të jetë aktive; ky dallim është i qëllimshëm.

## 3.9 Rezultatet kryesore dhe interpretimi

Tabela 8. Mesatarja ± devijimi standard mbi 15 ekzekutime për politikë; rrjeti kryesor dhe rezervimi i plotë RAM/BW.

| Metrika | IQR-MC pa dublime | Adaptiv i kalibruar |
| --- | --- | --- |
| Energjia (kWh) | 91,0640 ± 1,6768 | 96,3964 ± 3,8765 |
| Migrimet | 315,73 ± 48,32 | 76,73 ± 14,36 |
| Mungesa e CPU-së (%) | 0,25925 ± 0,10911 | 0,04052 ± 0,03432 |
| SLATAH (%) | 5,7426 ± 1,2930 | 0,9396 ± 0,3870 |
| PDM (%) | 0,20301 ± 0,05277 | 0,02237 ± 0,01048 |
| SLAV (raport) | 0,000120760 ± 0,000050871 | 0,000002314 ± 0,000001995 |
| ESV (kWh × raport) | 0,01098208 ± 0,00462095 | 0,00021898 ± 0,00018072 |
| Hosta me CPU aktive | 39,805 ± 0,676 | 42,090 ± 1,519 |

![Rezultatet kryesore](figura/enhanced_main.png)

Figura 3. Krahasimi i energjisë, migrimeve dhe mungesës së CPU-së. Burimi: enhanced_metrics.csv, 15 çifte; kolonat tregojnë mesataren.

Algoritmi adaptiv ul migrimet me 75,70% dhe mungesën e CPU-së me 84,37%, por rrit energjinë me 5,86%. Shpjegimi i mbështetur nga matjet është se mban mesatarisht 42,09 hosta me CPU aktive kundrejt 39,81 të referencës dhe konsolidon më rrallë. Kjo jep më shumë hapësirë për ngarkesën dhe më pak penalitete migrimi, por paguan fuqinë idle të më shumë hostave.

SLAV ulet rreth 98,08%, ndërsa ESV rreth 98,01%. Këto tregojnë përmirësim të objektivit të kombinuar të energjisë me degradimin, por nuk zëvendësojnë faktin se kWh rritet. Nuk është e saktë të thuhet se politika kursen energji në skenarin kryesor.

Tabela 9. Rezultatet sipas ditës; mesatare mbi pesë fara për secilën politikë.

| Dita | E IQR (kWh) | E AEA (kWh) | M IQR | M AEA |
| --- | --- | --- | --- | --- |
| 20110303 | 91,347 | 98,376 | 310,2 | 71,8 |
| 20110306 | 91,903 | 96,307 | 344,4 | 74,4 |
| 20110309 | 89,942 | 94,506 | 292,6 | 84,0 |

Dy nga 15 çiftet kanë energji adaptive më të ulët; shumica tregojnë koston energjetike të konservatorizmit. Diferenca mesatare çiftore e energjisë është +5,3324 kWh. Një interval eksplorues t me 14 shkallë lirie jep [3,2416; 7,4232] kWh. Për migrimet diferenca është −239,0 me interval [−269,56; −208,44]. Këto intervale përshkruajnë konfigurimet e përzgjedhura; gjurmët mes farave mund të mbivendosen dhe nuk janë 15 ditë të pavarura. Prandaj nuk përdoren si garanci statistikore për popullatën e të gjitha qendrave cloud.

![Energjia gjatë kohës](figura/enhanced_timeseries.png)

Figura 4. Energjia kumulative për ditën 20110303, fara 11. Burimi: timeseries.csv i dy ekzekutimeve enh_main. Një çift është ilustrim, jo zëvendësim për mesataren e 15 çifteve.

## 3.10 Ndikimi i topologjisë dhe bandwidth-it

Prova e rrjetit ruan ditën 20110303, pesë farat, 120 VM dhe 80 hosta. Ndryshon vetëm bandwidth-i i core-it nga 10 Gbit/s në 50 Mbit/s; modeli i rezervimit përdoret për të dy politikat. Parametrat e kalibruar nuk rioptimizohet mbi këtë rezultat.

Tabela 10. Ndikimi i core-it; mesatare mbi të njëjtat pesë fara të datës 20110303.

| Core | Politika | E (kWh) | Migrimet | CPU (%) |
| --- | --- | --- | --- | --- |
| 10 Gbit/s | IQR-MC | 91,347 | 310,2 | 0,22041 |
| 10 Gbit/s | Adaptiv | 98,376 | 71,8 | 0,03210 |
| 50 Mbit/s | IQR-MC | 128,543 | 549,6 | 3,85256 |
| 50 Mbit/s | Adaptiv | 96,499 | 69,8 | 0,01356 |

![Ndikimi i rrjetit](figura/enhanced_network.png)

Figura 5. Ndryshimi i energjisë dhe mungesës së CPU-së kur core-i kufizohet. Burimi: grupet enh_main dhe enh_network_50m, vetëm dita 20110303.

Me core 50 Mbit/s, referenca arrin 128,5432 kWh, ndërsa politika adaptive 96,4985 kWh, rreth 24,93% më pak. Mungesa e CPU-së është 3,85256% kundrejt 0,01356%. Radhët e gjata e mbajnë VM-në në gjendje migrimi dhe ndikojnë më shumë referencën me shumë migrime. Ky rezultat është kushtor ndaj modelit konservativ të pritjes dhe nuk duhet përgjithësuar në çdo rrjet real.

## 3.11 Ndjeshmëria e parametrave dhe kontributi i pjesëve

Tabela 11. Provat shtesë në 20110303, vetëm farat 11 dhe 22; mesataret nuk krahasohen me 15 ekzekutimet e plota.

| Varianti | E (kWh) | Migrimet | CPU (%) |
| --- | --- | --- | --- |
| Konfigurimi i zgjedhur | 96,784 | 75,5 | 0,01995 |
| Pa parashikim | 94,405 | 87,5 | 0,02660 |
| Cooldown 0 s | 90,522 | 188,5 | 0,07860 |
| Pesha e riskut 0 | 96,784 | 75,5 | 0,01995 |
| Horizonti 900 s | 96,784 | 75,5 | 0,01995 |
| Horizonti 3600 s | 96,784 | 75,5 | 0,01995 |
| Pragu i ulët 0,60 | 96,784 | 75,5 | 0,01995 |

Heqja e parashikimit ul energjinë në këtë nëngrup, por rrit migrimet dhe mungesën e CPU-së. Cooldown zero ul edhe më shumë energjinë, me më shumë migrime dhe degradim. Kjo mbështet interpretimin e cooldown-it si kontroll stabiliteti me kosto energjetike.

Pesha e riskut zero është tashmë konfigurimi final, prandaj rreshti i saj është kontroll riprodhimi, jo provë përfitimi. Ndryshimi i horizontit në 900 ose 3600 s dhe i pragut të ulët në 0,60 nuk ndryshoi rezultatet për këto dy fara. Kjo tregon se vendimet këtu nuk ishin të ndjeshme ndaj atyre ndryshimeve; nuk provon se testi i përfitimit është i panevojshëm në çdo skenar. Testi determinist me horizont zero verifikon degën e refuzimit.

## 3.12 Validimi, testet dhe boshllëqet e korrigjuara

Komanda run.bat test ekzekuton 27 kontrolle: 9 numerike dhe 18 për vendimmarrjen, burimet dhe rrjetin. Provat numerike mbulojnë EWMA, rritjen aktuale të ngarkesës, kufijtë, integrimin me peshë kohore, fundin e intervalit dhe njësitë e migrimit. Provat e vendimeve thërrasin metodat reale të politikës, jo një kopje të algoritmit në test.

Tabela 12. Rastet kritike të testuara dhe rezultati i pritur.

| Rasti | Sjellja që verifikohet |
| --- | --- |
| RAM i pamjaftueshëm | Nuk zgjidhet destinacion; RAM-i i tij mbetet i pandryshuar. |
| CPU e parashikuar mbi prag | Destinacioni refuzohet. |
| VM brenda cooldown-it | Nuk përzgjidhet në situatë jo emergjente. |
| Kërkesë CPU > 100% | Lejohet zgjedhja pavarësisht cooldown-it. |
| Vetëm një nga dy VM përshtatet | Anulohet i gjithë konsolidimi dhe lirohen rezervimet e përkohshme. |
| Horizont përfitimi zero | Refuzohet edhe një vendosje e realizueshme dhe pastrohet destinacioni. |
| Vetëm një vëzhgim nën prag | Nuk bëhet konsolidim; pas dy vëzhgimeve lejohet. |
| Fundi i planifikimit | VM-të rikthehen në hostat burim derisa të ekzekutohen ngjarjet. |
| Dy migrime në lidhje të përbashkët | Intervalet serializohen dhe bandwidth-i respektohet. |
| VM me CPU zero | Rezervon RAM/BW dhe hosti konsumon fuqi idle. |

Verifikimi i 72 ekzekutimeve kontrolloi 3710880 gjendje burimesh dhe 13123 rezervime migrimi. Nuk u gjet tejkalim RAM/BW ose mbivendosje në të njëjtën lidhje. Përdorimi maksimal i RAM-it ishte 99,9268% e hostit dhe BW i rezervuar maksimumi 60%. Të gjitha VM-të u krijuan, çdo ekzekutim arriti 24 orë dhe të gjitha migrimet e nisura përfunduan brenda horizontit në rastet e matura.

Rezultatet e këtyre kontrolleve ruhen në enhanced_verification.json. Kufizimi i tyre është se gjendjet RAM/BW kontrollohen në pikat e regjistruara dhe mbështeten edhe te provisioner-at e CloudSim; nuk përbëjnë provë formale të të gjithë programit.

## 3.13 Dallimi nga eksperimentet historike

Paketa ruan 63 ekzekutime të mëparshme: 30 kryesore CPU-only, 15 ndjeshmëri, 2 në shkallën origjinale me 800 hosta/1052 VM dhe 16 kontrolle të referencës. Ato nuk bashkohen me 72 ekzekutimet e reja. Në ato prova, UtilizationModelNull bën që kërkesat dinamike RAM/BW të jenë zero pas instancimit; RAM-i nominal shërben për kohën e migrimit, por nuk është rezervim i plotë i vazhdueshëm.

Në 30 rastet historike, mesatarja e energjisë ishte 19,8546 kWh për referencën origjinale dhe 18,1213 kWh për algoritmin me cooldown 900 s/peshë risku 0,20. Ky përmirësim 8,73% është i atij modeli dhe nuk përdoret si rezultat i konfigurimit të ri. Për më tepër, referenca origjinale kishte regjistrime migrimi të dyfishta në të njëjtën kohë; kontrollet pa dublime e veçojnë këtë sjellje. Prandaj referenca kryesore e rishikimit është IQR-MC pa dublime, me të njëjtat burime si politika adaptive.

Ndryshimi nga rreth 20 kWh në rreth 90–96 kWh nuk është vetëm efekt i algoritmit. Ai lidhet me ruajtjen e VM-ve kur CPU-ja është zero, rezervimin real të RAM-it, energjinë idle dhe modelin e rrjetit. Nuk bëhet një krahasim shkakor i këtyre ndryshimeve një nga një, sepse ato u aktivizuan së bashku. Përfundimi i mbështetur është se supozimet e modelit mund ta ndryshojnë ndjeshëm vlerësimin.

## 3.14 Riprodhimi dhe ndërfaqja demonstrative

Projekti hapet si dosje në VS Code. Komandat ekzekutohen nga CloudSim_Grupi11. Skedarët run.bat dhe run.ps1 gjejnë JDK-në; në këtë kompjuter ekziston edhe JDK-ja lokale e hapësirës së punës. Për një kompjuter tjetër nevojitet JDK 8+ i instaluar dhe java/javac në PATH ose JAVA_HOME.

```text
run.bat test
run.bat enhanced
python analyze_enhanced.py
hap_interface.bat
```

Komanda enhanced riekzekuton kalibrimin dhe të 72 rastet. analyze_enhanced.py verifikon rezultatet dhe krijon tabelat/grafikët; kërkon Python dhe matplotlib vetëm për analizë. Simulimi dhe algoritmi janë Java. Për një provë të vetme me parametrat e ruajtur përdoret run.bat reserved-single 20110303 11 120 80 adaptive 1800. Argumenti i fundit ruhet për pajtueshmëri të sintaksës; në reserved-single parametrat lexohen nga calibration_selection.json, që ndërfaqja të riprodhojë konfigurimin e raportit.

Ndërfaqja hapet në http://127.0.0.1:8765. Ajo tregon hostat, CPU-në, VM-të, energjinë kumulative dhe migrimet e regjistruara; lejon play/pause dhe zhvendosjen në kohë. Butoni Ekzekuto në Java nis dy procese reale CloudSim me të njëjtat hyrje. Animacioni pastaj rishfaq CSV-të e përfunduara. Nuk është monitorim i serverëve fizikë ose GUI e vetë CloudSim.

Dosjet custom_reserved janë demonstrime të veçuara; nuk ndryshojnë 72 rastet e raportit. README.md shpjegon komandat, strukturën dhe përputhjen e rezultateve. PROVENANCE.json dhe SHA256SUMS.txt ruajnë versionet dhe integritetin. Licencat e CloudSim dhe varësive përfshihen në paketë.

## 3.15 Kufizimet dhe kërcënimet ndaj vlefshmërisë

CPU-ja bazohet në gjurmë historike PlanetLab, ndërsa RAM/BW janë rezervime konstante sintetike. Tre ditë testimi dhe 120 VM nuk përfaqësojnë çdo aplikacion, qendër ose shkallë moderne. Gjurmët mes farave mund të mbivendosen. Kalibrimi përdor vetëm një ditë dhe dy fara; duhet më shumë ngarkesë për të rekomanduar parametrat në një sistem real.

Modeli i rrjetit përdor rezervim serial të lidhjeve dhe penalizon VM-në edhe gjatë pritjes. Nuk modelon pre-copy, dirty pages, downtime të veçantë, transferim disku ose humbje paketash. Hostat fiken pa vonesë nisjeje dhe pa kosto pajisjeje. Fuqia varet nga CPU-ja dhe prania e VM-së, pa modele të veçanta energjie për RAM, disk, rrjet dhe ftohje.

Objektivi J dhe testi i kostos së migrimit janë heuristika; nuk japin provë optimaliteti. Rezultatet mbështesin uljen e migrimeve dhe degradimit në kushtet e testuara, si dhe tregojnë koston energjetike në rrjetin e shpejtë. Një hap i ardhshëm do të ishte vlerësimi me më shumë ditë, gjurmë RAM/BW dhe model migrimi me trafik të ndarë dinamikisht.

# IV. Përfundime

Projekti realizon zgjerimin e shembullit IqrMc me një algoritëm adaptiv të implementuar në CloudSim. Ai përdor historikun e CPU-së, IQR, MC, cooldown dhe konsolidim me kontroll përfitimi. Arkitektura, hyrjet, njësitë e metrikave dhe rrjedha e vendimeve janë të dokumentuara dhe lidhen me skedarët Java të dorëzuar.

Rishikimi plotësoi rezervimin real të RAM/BW, trajtimin e VM-ve me CPU zero, energjinë idle, topologjinë me kufizime të lidhjeve, kalibrimin e ndarë nga testimi dhe testet e degëve kritike. Janë 72 simulime të reja dhe 27 kontrolle deterministe; historikët lejojnë verifikim të pavarur.

Në skenarin kryesor, migrimet ulen 75,70% dhe mungesa e CPU-së 84,37%, ndërsa energjia rritet 5,86%. Në skenarin me core të kufizuar 50 Mbit/s, energjia adaptive është rreth 24,93% më e ulët se referenca. Prandaj përfundimi është se politika përmirëson stabilitetin dhe cilësinë e kapacitetit të CPU-së, ndërsa përfitimi energjetik varet nga ngarkesa dhe rrjeti.

Përmirësimi i të gjitha metrikave në të njëjtën kohë nuk u arrit në rrjetin kryesor. Kjo është një gjetje e projektit: vendimet e menaxhimit duhen vlerësuar sipas prioriteteve të shërbimit dhe supozimeve të modelit. Paketa lokale dhe ndërfaqja sigurojnë demonstrim të punës pa nevojë për infrastrukturë cloud reale.

# V. Referencat

[1] P. Mell dhe T. Grance, “The NIST Definition of Cloud Computing,” NIST SP 800-145, 2011. DOI: 10.6028/NIST.SP.800-145. https://csrc.nist.gov/pubs/sp/800/145/final

[2] R. N. Calheiros, R. Ranjan, A. Beloglazov, C. A. F. De Rose dhe R. Buyya, “CloudSim: a toolkit for modeling and simulation of cloud computing environments and evaluation of resource provisioning algorithms,” Software: Practice and Experience, 41(1), 23–50, 2011. DOI: 10.1002/spe.995. https://onlinelibrary.wiley.com/doi/10.1002/spe.995

[3] Cloudslab, “CloudSim 3.0.3,” publikim zyrtar dhe kodi i shembujve power, 2013. https://github.com/Cloudslab/cloudsim/releases/tag/cloudsim-3.0.3

[4] A. Beloglazov dhe R. Buyya, “Optimal Online Deterministic Algorithms and Adaptive Heuristics for Energy and Performance Efficient Dynamic Consolidation of Virtual Machines in Cloud Data Centers,” Concurrency and Computation: Practice and Experience, 24, 1397–1420, 2012. DOI: 10.1002/cpe.1867. https://clouds.cis.unimelb.edu.au/papers/Optimal-VM-Consolidation-CCPE2011.pdf

[5] A. Beloglazov, J. Abawajy dhe R. Buyya, “Energy-aware resource allocation heuristics for efficient management of data centers for Cloud computing,” Future Generation Computer Systems, 28, 755–768, 2012. DOI: 10.1016/j.future.2011.04.017. https://beloglazov.info/papers/2011-energy-aware-fgcs.pdf

[6] Apache Software Foundation, “OLSMultipleLinearRegression,” Apache Commons Math API 3.6.1, dokumentacion për regresionin OLS. Implementimi lokal i CloudSim përdor bibliotekën 3.2. https://commons.apache.org/proper/commons-math/javadocs/api-3.6.1/org/apache/commons/math3/stat/regression/OLSMultipleLinearRegression.html

[7] K. Park dhe V. S. Pai, “CoMon: A Monitoring Infrastructure for PlanetLab,” shërbimi dhe dokumentacioni i CoMon. https://codeen.cs.princeton.edu/comon/

[8] Standard Performance Evaluation Corporation, “SPECpower_ssj2008: Hewlett-Packard ProLiant ML110 G4,” rezultat 00338, 2011. https://www.spec.org/power_ssj2008/results/res2011q1/power_ssj2008-20110124-00338.html

[9] Standard Performance Evaluation Corporation, “SPECpower_ssj2008: Hewlett-Packard ProLiant ML110 G5,” rezultat 00339, 2011. https://www.spec.org/power_ssj2008/results/res2011q1/power_ssj2008-20110124-00339.html

[10] L. A. Barroso dhe U. Hölzle, “The Case for Energy-Proportional Computing,” Computer, 40(12), 33–37, 2007. DOI: 10.1109/MC.2007.443. https://research.google/pubs/the-case-for-energy-proportional-computing/

[11] C. Clark, K. Fraser, S. Hand, J. G. Hansen, E. Jul, C. Limpach, I. Pratt dhe A. Warfield, “Live Migration of Virtual Machines,” Proceedings of USENIX NSDI, 273–286, 2005. https://www.usenix.org/legacy/publications/library/proceedings/nsdi05/tech/full_papers/clark/clark_html/index.html

[12] NIST/SEMATECH, “EWMA Control Charts,” e-Handbook of Statistical Methods, seksioni 6.3.2.4. https://itl.nist.gov/div898/handbook/pmc/section3/pmc324.htm

Të gjitha burimet online u kontrolluan më 13 dhjetor 2026. Rezultatet numerike, diagramet dhe testet e raportit janë gjeneruar nga skedarët e kësaj pakete; burimet e jashtme mbështesin metodën dhe komponentët, jo rezultatet e matura këtu.
