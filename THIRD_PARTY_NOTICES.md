# Prejardhja dhe njoftimet e bibliotekave

## CloudSim 3.0.3

Burimi zyrtar: https://github.com/Cloudslab/cloudsim/releases/tag/cloudsim-3.0.3.

Bibliotekat `lib/cloudsim-3.0.3.jar` dhe `lib/cloudsim-examples-3.0.3.jar` janë marrë nga ZIP-i zyrtar i lëshimit, pa ndryshuar JAR-et. Burimet përkatëse përfshihen në `vendor/cloudsim-3.0.3-sources.jar` dhe `vendor/cloudsim-examples-3.0.3-sources.jar`. Gjurmët në `workload/` janë kopjuar pa ndryshuar mostrat nga `examples/workload/planetlab/` i të njëjtit lëshim.

Copyright i bibliotekës: The University of Melbourne, Australia, dhe kontribuesit e identifikuar në burimin përkatës. Skedari i licencës së shpërndarjes është ruajtur pa ndryshim si `vendor/CloudSim-license.txt`. Ai përmban GNU Lesser General Public License, version 3. Teksti i GNU GPL version 3, të cilit ajo i referohet, është në `vendor/GPL-3.0.txt`. Titujt dhe njoftimet e skedarëve origjinalë ruhen në burimet e shpërndara.

Për politikat dhe ngarkesat e paketës power citohet:

Anton Beloglazov dhe Rajkumar Buyya. “Optimal Online Deterministic Algorithms and Adaptive Heuristics for Energy and Performance Efficient Dynamic Consolidation of Virtual Machines in Cloud Data Centers.” Concurrency and Computation: Practice and Experience 24(13), 1397-1420, 2012. https://doi.org/10.1002/cpe.1867.

Për simulatorin citohet:

Rodrigo N. Calheiros, Rajiv Ranjan, Anton Beloglazov, César A. F. De Rose dhe Rajkumar Buyya. “CloudSim: A Toolkit for Modeling and Simulation of Cloud Computing Environments and Evaluation of Resource Provisioning Algorithms.” Software: Practice and Experience 41(1), 23-50, 2011. https://doi.org/10.1002/spe.995.

## Apache Commons Math 3.2

`lib/commons-math3-3.2.jar` është shkarkuar nga Maven Central:
https://repo.maven.apache.org/maven2/org/apache/commons/commons-math3/3.2/commons-math3-3.2.jar.

Licenca dhe njoftimi META-INF janë nxjerrë pa ndryshim në `vendor/CommonsMath-LICENSE.txt` dhe `vendor/CommonsMath-NOTICE.txt`. Apache Commons Math është bibliotekë e Apache Software Foundation dhe shpërndahet me Apache License 2.0.

## Zgjerimi i këtij projekti

Kodi në `src/main/java/al/grupi11/cloudsim/` është zgjerimi i projektit mbi API-të e CloudSim. Ai nuk zëvendëson motorin e simulatorit. `AdaptiveEnergyAwarePolicy` ripërdor mekanizmin e planifikimit IQR dhe regresionin e MC. Përzgjedhja me pritje dhe rezerva MMT ndjekin përkufizimet e politikave origjinale, të përshtatura për grupin e kandidatëve të lejuar.

Burimi i plotë i zgjerimit, skriptet e kompilimit dhe bibliotekat e ndara mundësojnë ndryshimin dhe rilidhjen me bibliotekën. Për kodin e projektit përdoren të njëjtat kushte LGPLv3 të përfshira në `LICENSE.txt` dhe `vendor/GPL-3.0.txt`. Dokumentacioni identifikon qartë pjesët e marra nga CloudSim dhe mekanizmat e rinj të eksperimentit.

JDK-ja portative dhe mjetet e gjenerimit të dokumenteve janë mjete lokale të përgatitjes. Ato nuk janë të përfshira në ZIP-in e projektit. Bibliotekat e Python-it nuk nevojiten për simulimin Java.
