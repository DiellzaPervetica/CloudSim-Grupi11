# Udhëzues për prezantimin dhe mbrojtjen

Prezantimi ka 16 slajde me shënime për folësin. Synoni 10–12 minuta dhe një demonstrim të shkurtër.

Diellza mund të shpjegojë slajdet 1–8: problemin, CloudSim, burimet, rrjetin dhe algoritmin. Fatjeta mund të shpjegojë 9–15: kalibrimin, protokollin, metrikat, rezultatet, testet dhe kufizimet. Slajdi 16 shërben për demonstrimin dhe burimet. Kjo ndarje është propozim për përgatitje.

## Mesazhi që duhet mbrojtur

“Zgjeruam IqrMc në Java/CloudSim me parashikim, cooldown dhe konsolidim me kontroll përfitimi. Rezervuam realisht RAM/BW dhe modeluam rrugët e migrimit. Në 15 çiftet kryesore, migrimet ulen 75,70% dhe mungesa e CPU-së 84,37%, por energjia rritet 5,86%. Në core 50 Mbit/s adaptivi konsumon më pak energji se referenca. Pra kemi një kompromis të matur, jo fitore universale në çdo metrikë.”

Mos thoni se rezultati kryesor kursen 8,73% energji. Ai numër i përket 63 provave historike me model CPU-only; nuk është konfigurimi i ri me rezervim të plotë.

## Demonstrimi

1. Hapni dosjen në VS Code dhe tregoni `HistoryVm.java`: kërkesat e plota RAM/BW. Tregoni `forecast`, `findHostForVm` dhe kushtin e përfitimit në `AdaptiveEnergyAwarePolicy.java`.
2. Ekzekutoni `run.bat test`; shpjegoni një test me RAM të pamjaftueshëm, rollback dhe emergjencë që anashkalon cooldown.
3. Hapni `hap_interface.bat`. Shtypni “Ekzekuto në Java”, prisni përfundimin dhe përdorni play/pause e timeline.
4. Ndërroni IQR-MC/adaptiv, klikoni hosta dhe shpjegoni CPU-në, RAM-in rezident dhe migrimet. Animacioni rishfaq CSV, ndërsa butoni nis simulim real Java.
5. Hapni `results/enhanced_metrics.csv` dhe `results/enhanced_verification.json`; tregoni se ekzistojnë 72 raste dhe kontrolle të pavarura.

## Pyetje të mundshme

**Pse nuk përdorët Azure ose Docker?** Detyra kërkon simulatorin CloudSim. VM-të modelohen si objekte Java; Azure do të ishte një eksperiment tjetër.

**Çfarë do të thotë IQR dhe MC?** IQR është Q3−Q1 i historikut të hostit. MC përdor maksimumin e R² të regresionit të shumëfishtë, me fallback MMT kur historiku/regresioni nuk mjafton.

**Pse RAM-i quhet realisht i rezervuar?** `HistoryVm` kthen kërkesën nominale edhe pas instancimit. Provisioner-at e hostit e kufizojnë RAM/BW; nuk mbështetemi vetëm në modelin Null të cloudlet-it.

**Pse adaptivi harxhon më shumë energji në rrjetin kryesor?** Konsolidon më pak dhe mban mesatarisht më shumë hosta me CPU aktive. Fuqia idle është e konsiderueshme. Kjo ul migrimet dhe mungesën e CPU-së, por rrit kWh.

**Pse w_r = 0?** U zgjodh nga grid-i i kalibrimit në një ditë të veçuar. Termi i butë i riskut është i çaktivizuar; kufiri i fortë i pragut CPU mbetet aktiv. Nuk pretendojmë se 0 është optimali për çdo ngarkesë.

**A është rrjeti realist?** Është abstraksion me dy rack-e dhe rezervim serial të lidhjeve. VM-ja penalizohet edhe në radhë. Nuk modelohen dirty pages, pre-copy ose trafiku i paketave; ky supozim shpjegon një pjesë të efektit në 50 Mbit/s.

**Çfarë është SLA këtu?** Proxy i mungesës së kapacitetit të CPU-së. SLAV = SLATAH × PDM, jo kontratë biznesi dhe jo vonesë aplikative e matur.

**A janë të gjitha farat të pavarura?** Jo domosdoshmërisht: nënmostrat mund të përmbajnë gjurmë të përbashkëta. Intervalet statistikore janë eksploruese; tri ditët nuk përfaqësojnë të gjitha ngarkesat.

**Pse 63 + 72?** 63 provojnë modelin historik dhe çështjen e dublimeve; 72 provojnë modelin e ri me RAM/BW, rrjet, kalibrim dhe ndjeshmëri. Mesataret mbahen veçmas.

**A e garanton projekti notën maksimale?** Jo. Vlerësimi i profesorit përfshin dokumentimin, demonstrimin dhe kuptimin tuaj në prezantim. Përgatitni shpjegimin e çdo grafiku dhe kushti të algoritmit.
