GODZILLA BLOODBATH - Forge 1.20.1 (47.x)   [khong can mod phu thuoc]

CACH 1 (de nhat, khong cai gi): day thu muc nay len 1 repo GitHub -> tab Actions -> "Build mod" -> Run workflow
   -> tai artifact "godzilla_bloodbath-jar" -> giai nen ra file .jar.

CACH 2 (tren laptop): cai JDK 17 (Temurin) + Gradle 8.1.1, mo terminal trong thu muc nay:
   gradle build        (hoac bam doi build.bat tren Windows; lan dau tai Forge, can Internet)
   Ket qua: build/libs/godzilla_bloodbath-1.0.0-forge-1.20.1.jar

Bo file .jar vao .minecraft/mods (Forge 1.20.1).
Trong game: "Godzilla Bloodbath Spawn Egg" (tab Spawn Eggs) hoac /summon godzilla_bloodbath:godzilla
Tu spawn moi 3 ngay (chinh trong config/godzilla_bloodbath-common.toml).

Credits: model "Godzilla bloodbath [Analog horror]" by dinoguy263allo (CC BY 4.0); Godzilla (c) Toho. Fan mod, phi thuong mai.
