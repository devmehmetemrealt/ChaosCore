# ChaosCore - CHAOS SMP (v2)

Paper **1.21.8** (Java 21) icin: kayit/giris, yetki, menuler, kaynak paketi, hile korumasi, yonetim paneli, dizayn cubugu ve daha fazlasi.
Sunucu IP: `chaosmp.skymc.io` (cracked / `online-mode=false` icin tasarlandi).

> **Durum:** Kod bu ortamda derlenemedi (Maven/Paper depolarina erisim yok). Ilk gercek derleme GitHub Actions'ta olur.
> Derleme hatasi cikarsa Actions logunu bana gonder, duzeltirim. Oyun ici gorunumler (menu zeminleri, HUD) test edilmedi; hizalama ayari gerekebilir.

## Kurulum
1. Klasoru GitHub'a yukle (`main`). Actions otomatik derler: **jar** (`ChaosCore`) ve **kaynak paketi** (`ChaosSMP-Pack`).
2. `main`'e her push'ta jar + paket `pack-latest` surumune de yuklenir:
   `https://github.com/<kullanici>/<repo>/releases/download/pack-latest/ChaosSMP-Pack.zip`
3. Jar'i `plugins/` klasorune at, sunucuyu bir kez baslat.
4. `plugins/ChaosCore/config.yml`:
   - `resource-pack.url` = yukaridaki adres, `resource-pack.sha1` = Actions ozetindeki **SHA1**
     (SHA1'i her zaman Actions'tan al; yerelde uretilen zip farkli hash verebilir)
   - `discord-link`, `info.discord`, `info.magaza` alanlarini duzenle
5. Sunucuya gir, `/register <sifre> <sifre>` ile hesap olustur.
6. Konsoldan kendine rutbe ver: `rank set <isim> owner` -> `/chaos reload`

Paketi baska yere (kendi sunucun/CDN) barindirmak istersen `ChaosSMP-Pack.zip` dosyasini yukle, url+sha1 yaz. `required: true` ise oyuncu paketi kabul etmeden giremez.

## Ozellikler
| Alan | Aciklama |
|---|---|
| Kayit / giris | `/register /login /changepassword /unregister`; PBKDF2 sifreleme, IP oturumu, deneme siniri, bot/IP korumasi. Yetkiler **giristen sonra** verilir (isim taklidine karsi) |
| Kaynak paketi | Girince otomatik indirilir: modern can/aclik/zirh/XP/hotbar, ince boss bar, ozel ESC menusu dugmeleri ve Turkce metinler, menu zeminleri, rutbe ikonlari, logo |
| Menuler | `/menu` ana menu: kurallar, yetkililer, aktif oyuncular, skin, kasa, ev, warp. Girince otomatik acilir |
| Yonetim paneli | `/panel` (`chaos.panel`): oyuncu sec -> at/yasakla/sustur/dondur/tp/can/envanter/oyun modu/uyari; sunucu ayarlari (bakim, sohbet kilidi, PvP, gunduz/gece, hava, hile korumasi) |
| Skin | `/skin <premium isim>`, `/skin reset`, `/skin` menusu; kaydedilir, her giriste uygulanir |
| Hile korumasi | speed, fly, reach, killaura, autoclicker, nuker, fastplace; ihlal puani, yetkili uyarisi, geri cekme, atma. **Temel koruma**, Grim/Vulcan yerine gecmez. X-ray icin Paper `anti-xray` ayarini ac |
| Cezalar | `/at /yasakla /tempban /unban /mute /unmute /freeze /warn /warnings` |
| Dizayn cubugu | `/ozelcubukal` (`chaos.wand`): sol tik pos1, sag tik pos2. `//set //replace //walls //sphere //cyl //copy //paste //undo //redo //size //desel` |
| Oyuncu komutlari | `/msg /r /ignore /afk /near /back /rtp /warp /warps /hat /trash /workbench /seen /playtime /list /report /rehber /komutlar /paket` ve v1 komutlari |
| Rehber | `/rehber` kitap, `/komutlar` liste (`guide.yml`) |
| Boss bar | Ustte donen mesajlar, IP gosterir (`bossbar` bolumu) |
| Tab / scoreboard / name tag | Paket yukluyse logo ve ikonlu surum (`*-pack` anahtarlari) |

## Paket uretimi
`python resourcepack/build_pack.py` (gerek: `pip install pillow`) -> `resourcepack/ChaosSMP-Pack.zip`.
Renkler, ikonlar ve yazilar scriptin icinde; degistirip push et, paket yeniden uretilir (yeni SHA1'i config'e yaz).
Menu zemin sirasi (``...) `gui/MenuBg.java` ile eslesmelidir.

## Notlar
- Skin cekme icin sunucunun Mojang'a internet erisimi olmali.
- Rutbeler `groups.yml`, hesaplar `auth.yml`, cezalar `punish.yml`, skinler `skins.yml`.
- LuckPerms vb. baska yetki eklentisiyle birlikte kullanma.
- Cracked sunucuda `unregister`/hesap silme yetkisi `chaos.auth.admin`.
