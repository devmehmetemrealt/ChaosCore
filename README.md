# ChaosCore - CHAOS SMP

Paper **1.21.8** (Java 21) icin yonetim, giris ve yetki eklentisi.

## Kurulum
1. Bu klasoru GitHub'a yukle (`main` branch). `Actions` sekmesi jar'i otomatik derler.
2. Actions > son calisma > **Artifacts > ChaosCore** icinden jar'i indir.
   (`git tag v1.0.0 && git push --tags` yaparsan Releases'a da jar eklenir.)
3. Jar'i `plugins/` klasorune at, sunucuyu baslat.
4. Kendine kurucu rutbesi ver: konsoldan `rank set <isim> owner`
5. `plugins/ChaosCore/config.yml` icinde `server-ip` ve `info` (discord/magaza) alanlarini duzenle.

Yerelde derlemek icin: `mvn clean package` -> `target/ChaosCore-1.0.0.jar`

## Ozellikler
| Ozellik | Aciklama |
|---|---|
| Admin girisi | `chaos.admin` yetkisi olan girince herkese ses calar, ekranda **adminin ismi + Hos geldin** yazar |
| Tab menusu | Header/footer, placeholder destekli. `/tab` ile oyun icinden duzenlenir |
| Karsilama ekrani | Title + ses + sohbet kutusu, ilk giris icin ayri mesaj |
| Scoreboard | CHAOS SMP, kisiye ozel (rutbe, ping, online, sure, kill/death). `/sb` ile ac/kapat |
| Yetki sistemi | LuckPerms benzeri: grup, miras, kisisel yetki, joker (`*`), yasaklama (`-yetki`) |
| Name tag | Kafa ustunde ve tab'da rutbe prefix/suffix + isim rengi, agirliga gore siralama |
| /pv | Oyuncu kasalari (`chaos.pv.<sayi>` ile sayi artar) |
| Ev / spawn / tpa | `/sethome /home /delhome /homes /spawn /setspawn /tpa /tpaccept /tpdeny` (bekleme suresi var) |
| Yetkili araclari | `/vanish /staffmode /fly /god /heal /feed /gm /invsee /ec /clearchat /bc /sc /stafflist /speed /ping` |
| Sohbet | Rutbe prefix'li sohbet formati, ozel giris/cikis mesajlari |

## Komutlar
- `/rank` - rutbe yonetimi (`/rank help`)
  - `/rank create vip 10` , `/rank setprefix vip &a[VIP]` , `/rank addperm vip chaos.pv.3`
  - `/rank set <oyuncu> <grup>` , `/rank user <oyuncu> addperm <yetki>`
- `/tab header add &cYeni satir` , `/tab footer set 2 &7Yazi` , `/tab header remove 1` , `/tab reload`
- `/chaos reload` - config, rutbe ve tab dosyalarini yeniden yukler

## Yetkiler
`chaos.*` hepsini verir. Onemliler: `chaos.admin` (giris efekti), `chaos.staff` (yetkili listesi),
`chaos.rank`, `chaos.tab.edit`, `chaos.pv.<sayi>`, `chaos.homes.<sayi>`, `chaos.vanish`, `chaos.vanish.see`.

## Notlar
- Rutbeler `groups.yml`, kisisel ayarlar `users.yml`, kasalar `vaults/` icinde saklanir.
- Prefix'e bosluk koyma, isimle arasina otomatik bosluk eklenir.
- Joker yetki (`*`, `minecraft.command.*`) yalnizca o an kayitli yetkileri kapsar; yasaklamalari (`-x`) jokerden sonra yaz.
- LuckPerms vb. ayri bir yetki eklentisiyle birlikte kullanma, cakisir.
