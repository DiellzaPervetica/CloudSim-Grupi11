# Adaptive Energy-Aware VM Allocation in CloudSim

<table>
  <tr>
    <td width="150" align="center" valign="middle">
      <img src="docs/images/logo.png" alt="Emblema e Universitetit të Prishtinës" width="135" />
    </td>
    <td valign="top">
      <p><strong>Universiteti i Prishtinës “Hasan Prishtina”</strong></p>
      <p>Fakulteti i Inxhinierisë Elektrike dhe Kompjuterike</p>
      <p>Inxhinieri Kompjuterike dhe Softuerike – Programi Master, Semestri III</p>
      <p><strong>Projekti nga lënda:</strong> Menaxhimi i Burimeve në Cloud Computing, Lab. 2</p>
      <p><strong>Viti akademik:</strong> 2026/27</p>
      <p><strong>Profesor:</strong> Artan Mazrekaj</p>
      <p><strong>Grupi 11:</strong> Diellza Përvetica dhe Fatjeta Gashi</p>
    </td>
  </tr>
</table>

---

## Përmbajtja

1. [Përmbledhje e projektit](#përmbledhje-e-projektit)
2. [Qëllimi i punimit](#qëllimi-i-punimit)
3. [Demonstrimi i projektit](#demonstrimi-i-projektit)
4. [Struktura e repository-t](#struktura-e-repository-t)
5. [Implementimi teknik](#implementimi-teknik)
   - [Burimet dhe vendosja e VM-ve](#burimet-dhe-vendosja-e-vm-ve)
   - [Rrjeti dhe migrimet](#rrjeti-dhe-migrimet)
   - [Matja e energjisë](#matja-e-energjisë)
6. [Dizajni i eksperimenteve](#dizajni-i-eksperimenteve)
7. [Rezultatet](#rezultatet)
8. [Testimi dhe verifikimi](#testimi-dhe-verifikimi)
9. [Ekzekutimi dhe riprodhueshmëria](#ekzekutimi-dhe-riprodhueshmëria)
10. [Kufizimet](#kufizimet)
11. [Dokumentimi dhe referencat](#dokumentimi-dhe-referencat)
12. [Anëtarët e grupit](#anëtarët-e-grupit)

---

## Përmbledhje e projektit

Projekti zgjeron CloudSim 3.0.3 me një politikë **Adaptive Energy-Aware VM Allocation** dhe e krahason me politikën referencë IQR-MC pa dublime migrimi. Simulimi vlerëson vendosjen dhe konsolidimin e makinave virtuale duke ruajtur rezervimet e RAM-it dhe bandwidth-it dhe duke matur migrimet, mungesën e CPU-së dhe energjinë.

Eksperimentet kryesore përdorin 80 hosta heterogjenë, 120 VM, dy rack-e dhe një core 10 Gbit/s. Për krahasimin kryesor përdoren 15 çifte të barazuara, të ndërtuara nga tri ditë testimi dhe pesë fara.

**Gjendja më 14 dhjetor 2026:** korrigjimet teknike u verifikuan në 302 simulime të reja. Dokumentimi Word/PDF/Markdown, rezultatet CSV dhe prezantimi janë rifreskuar. Përmbledhja e korrigjimeve gjendet te [TEKNIKA_E_RREGULLUAR.md](TEKNIKA_E_RREGULLUAR.md).

## Qëllimi i punimit

Qëllimi është të zvogëlohen migrimet e panevojshme dhe mungesa e CPU-së, duke vlerësuar njëkohësisht koston energjetike dhe kufizimet e rrjetit. Politika adaptive kalibrohet në një ditë të veçantë, pastaj vlerësohet në ditë testimi që nuk janë përdorur gjatë zgjedhjes së parametrave.

Objektivat kryesore janë:

- të krahasohen politika adaptive dhe IQR-MC me hyrje dhe vendosje fillestare të çiftuara;
- të zbatohen rezervimet e RAM-it, bandwidth-it dhe kapacitetit të rrjetit gjatë vendosjes dhe migrimit;
- të rikalkulohen në mënyrë të pavarur metrikat e SLA-së dhe energjisë nga historikët e simulimit;
- të dokumentohen kompromiset dhe kufizimet e modelit pa pretenduar kursim universal energjie.

## Demonstrimi i projektit

Për demonstrimin interaktiv në Windows, hapni repository-n në File Explorer dhe nisni:

```bat
hap_interface.bat
```

Ndërfaqja hapet në `http://127.0.0.1:8765`. Play/pause dhe timeline rishfaqin rezultatet CSV; butoni **Ekzekuto në Java** nis dy simulime të reja dhe ngarkon matjet e tyre.

![Arkitektura e simulimit dhe komponentëve](dokumente/figura/enhanced_architecture.png)

## Struktura e repository-t

```text
.
├── README.md
├── run.bat / run.sh
├── src/main/java/al/grupi11/cloudsim/   # politikat dhe simulimi Java
├── results/                             # CSV, metrika, konfigurime dhe verifikime
├── interface/                           # ndërfaqja lokale e demonstrimit
├── workload/                            # gjurmët e ngarkesës PlanetLab
├── lib/ dhe vendor/                     # bibliotekat dhe varësitë
└── dokumente/                           # raporti, prezantimi dhe figurat
```

## Implementimi teknik

### Burimet dhe vendosja e VM-ve

`HistoryVm` ruan kërkesat nominale për RAM dhe bandwidth kur aktivizohet rezervimi. `ReservedPowerHost` e mban hostin aktiv për sa kohë që ka VM, edhe kur CPU-ja e përdorur është zero; kjo përfshin konsumin idle të hostit. Politika adaptive përdor kufizime për CPU, RAM, bandwidth dhe cooldown gjatë konsolidimit.

### Rrjeti dhe migrimet

`MigrationNetwork` rezervon kapacitetin në uplink-et e hosteve, ToR-at dhe core-in për rrugën e migrimit. Një VM mbetet në gjendjen `inMigration` edhe kur pret në radhë, prandaj koha e pritjes llogaritet me supozim konservativ. Rezervimet e rrjetit dhe të VM-ve eksportohen që verifikuesi t’i kontrollojë veçmas.

### Matja e energjisë

Fuqia e hosteve llogaritet me kurbat SPECpower dhe integrohet me trapez në intervalet kohore. Ndryshimi i pranisë së VM-ve zbatohet në çastin e ngjarjes. Historikët mbulojnë gjithë horizontin 0–86400 sekonda dhe energjia rikalkulohet në mënyrë të pavarur nga eksportet Java.

Modeli përdor CPU nga gjurmët PlanetLab, ndërsa RAM/BW rezervohen me vlera konstante. Këto rezerva janë zgjedhje të modelit të projektit, jo gjurmë reale të memories ose trafikut të aplikacioneve.

## Dizajni i eksperimenteve

Kalibrimi përdor ditën 20110322: 49 konfigurime (45 në grid-in fillestar dhe katër rafinime lokale), pesë fara dhe 250 simulime gjithsej. Tri ditët e testimit mbeten të ndara nga kalibrimi.

| Grupi i simulimeve | Numri | Qëllimi |
| --- | ---: | --- |
| Kalibrimi | 250 | Zgjedhja e konfigurimit, 49 × 5 fara |
| Krahasimi kryesor | 30 | Tri ditë × pesë fara × dy politika |
| Core 50 Mbit/s | 10 | Pesë fara × dy politika |
| Ndjeshmëria | 12 | Gjashtë variante × dy fara |
| **Gjithsej simulime të reja** | **302** | Verifikohen veçmas nga 63 rastet historike |

## Rezultatet

Mesataret kryesore janë llogaritur mbi 15 çifte testimi në core 10 Gbit/s.

| Metrika | IQR-MC pa dublime | Adaptiv i kalibruar |
| --- | ---: | ---: |
| Energji mesatare (kWh) | 89,4843 | 93,2050 |
| Migrime mesatare | 206,13 | 89,20 |
| Mungesa e CPU-së (%) | 0,13561 | 0,03725 |
| Hosta me CPU aktive | 39,52 | 41,26 |

Adaptivi ul migrimet me **56,73%** dhe mungesën e CPU-së me **72,53%**, por rrit energjinë mesatare me **4,16%** në skenarin kryesor. Me core 50 Mbit/s, energjia është 106,9415 kWh për referencën dhe 89,9757 kWh për adaptivin, pra **15,86% më pak** në atë skenar.

![Krahasimi i rezultateve kryesore](dokumente/figura/enhanced_main.png)

Këto janë rezultate të simulatorit dhe varen nga modeli konservativ i rezervimit të rrjetit. Përfundimi nuk është se politika kursen energji në çdo skenar.

## Testimi dhe verifikimi

Kontrollet e kodit përfshijnë 59 kontrolle Java dhe 11 teste regresioni Python. Verifikimi i 302 simulimeve të reja kaloi dhe përfshiu:

- 12 883 360 gjendje burimesh;
- 37 553 rezervime të bandwidth-it të migrimeve;
- 9 920 720 intervale energjie.

Rezultatet e verifikimit ruhen te [enhanced_verification.json](results/enhanced_verification.json), ndërsa versionet dhe përmbledhja e kontrolleve gjenden te [technical_validation.json](results/technical_validation.json).

## Ekzekutimi dhe riprodhueshmëria

Kërkohet JDK 8+ me `java` dhe `javac` në `PATH` ose `JAVA_HOME`. Python 3 kërkohet për analizën dhe testet e verifikuesit. Për grafikët, instaloni `matplotlib`; analiza numerike mund të kryhet edhe pa të.

Nga terminali, në rrënjën e repository-t:

```bat
run.bat test
python -m unittest -v test_verification
run.bat demo
run.bat enhanced
python analyze_enhanced.py
hap_interface.bat
```

- `run.bat test` ekzekuton 59 kontrollet Java; komanda Python ekzekuton 11 teste të verifikuesit.
- `run.bat demo` nis dy prova demonstrimi me konfigurimin e raportit. Daljet ruhen te `results/custom_reserved_*` dhe nuk përfshihen në 302 simulimet e raportuara.
- `run.bat enhanced` kalibron parametrat dhe ekzekuton grupet e eksperimenteve.
- `python analyze_enhanced.py --no-figures` verifikon metrikat pa kërkuar `matplotlib`.

Për një çift prove të vetme:

```bat
run.bat reserved-single 20110303 11 120 80 adaptive 1800
run.bat reserved-single 20110303 11 120 80 iqrmc_safe 1800
```

Në Linux/macOS përdorni komandat përkatëse nga `run.sh`, për shembull `sh run.sh test`, `sh run.sh enhanced` ose `sh run.sh interface`.

## Kufizimet

Modeli nuk simulon pre-copy, dirty pages, trafik paketash, energji të switch-eve ose ftohje. Trafiku i aplikacioneve nuk garon drejtpërdrejt me migrimet në një model të përbashkët. RAM/BW janë rezervime konstante dhe politika është heuristike, pa pretendim për optimum global. 63 rastet historike CPU-only mbahen të ndara nga rezultatet e reja, sepse përdorin supozime të tjera për burimet dhe migrimet.

## Dokumentimi dhe referencat

- [Dokumentimi Word](dokumente/Dokumentimi_Grupi11.docx), [PDF](dokumente/Dokumentimi_Grupi11.pdf) dhe [burimi Markdown](dokumente/Raporti.md)
- [Prezantimi PowerPoint](dokumente/Prezantimi_Grupi11.pptx), [PDF](dokumente/Prezantimi_Grupi11.pdf) dhe [burimi FODP](dokumente/Prezantimi_Grupi11.fodp)
- [Udhëzuesi i prezantimit](dokumente/Udhezues_prezantimi.md)
- [Korrigjimet teknike](TEKNIKA_E_RREGULLUAR.md) dhe [auditimi](AUDIT_TEKNIK.md)
- [Prejardhja e eksperimenteve](PROVENANCE.json), [manifesti SHA-256](SHA256SUMS.txt) dhe [njoftimet e palëve të treta](THIRD_PARTY_NOTICES.md)

## Anëtarët e grupit

- Diellza Përvetica
- Fatjeta Gashi

CloudSim 3.0.3, gjurmët PlanetLab dhe kurbat SPECpower atribuohen sipas listës së referencave në raport dhe skedarit `THIRD_PARTY_NOTICES.md`.