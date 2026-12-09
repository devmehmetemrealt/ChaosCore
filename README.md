# ChaosCore

CHAOS SMP için Paper 1.21.8 eklentisi. Java 21 + Maven + SQLite.

## Derleme
```bash
mvn clean package
```
Çıktı: `target/ChaosCore.jar`

GitHub Actions, `main` veya `master` dalına push / PR yapıldığında otomatik derler. JAR, Actions çalışmasının Artifacts bölümünden alınır.

## Kurulum
1. Sunucunun Java 21 ile çalıştığından emin ol.
2. `ChaosCore.jar` dosyasını `plugins/` klasörüne koy.
3. Sunucuyu başlat. Ayarlar `plugins/ChaosCore/config.yml`, veri `plugins/ChaosCore/chaoscore.db` altında tutulur.
4. Spawn ayarlamak için `/setspawn` kullan.

## Komutlar
- `/chaos help`, `/chaos reload`
- `/chaos setgroup <oyuncu> <grup>`
- `/chaos permission <oyuncu> <node> <true|false>`
- `/chaos prefix <grup> <metin>`
- `/chaos welcome <başlık>`
- `/chaos tab <header|footer> <metin>`
- `/pv [1-5]`
- `/msg <oyuncu> <mesaj>`, `/r <mesaj>`
- `/spawn`, `/setspawn`
- `/sethome [isim]`, `/home [isim]`, `/delhome [isim]`
- `/bal [oyuncu]`, `/pay <oyuncu> <miktar>`, `/eco <give|take|set> <oyuncu> <miktar>`

## Notlar
Bu ilk geliştirme sürümüdür. SQLite tabloları ve temel sistemler hazırdır. Yetki sistemi şu anda grup atama + oyuncu bazlı izin kaydı şeklindedir; tam LuckPerms özellikleri (kalıtım, wildcard, contexts, web editor) henüz yoktur. Menüdeki Discord ve kural içeriklerini config üzerinden sunucuna göre özelleştir. Sanal depo envanteri kapatıldığında kaydedilir.
