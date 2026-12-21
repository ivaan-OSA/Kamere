# Granične kamere

Android aplikacija koja prikazuje kamere sa graničnih prelaza uživo, dve odjednom.

## Preuzimanje

Najnoviji APK: **Releases → granicne-kamere.apk** (desno na stranici repozitorijuma).

## Kako se dodaju nove kamere za sve

Spisak kamera je u fajlu [`data/cameras.json`](data/cameras.json). Aplikacija ga preuzima
sa interneta pri svakom pokretanju (ili iz menija „Osveži spisak kamera“), pa za nove
kamere **ne treba nova verzija aplikacije**.

Novi unos izgleda ovako (zarez između unosa):

```json
{ "id": "rs-kelebija-ulaz", "country": "RS", "neighbor": "HU", "crossing": "Kelebija",
  "direction": "ulaz u Srbiju", "type": "hls", "url": "https://.../kamera.m3u8",
  "source": "MUP Srbije", "referer": "https://sajt-sa-kamerom/" }
```

- `id`: jedinstven naziv, bez razmaka
- `country` / `neighbor`: dvoslovne oznake (RS, BA, HR, HU, RO, BG, MK, ME, GR, AL, XK, MD…);
  po njima se pravi spisak „SRBIJA – MAĐARSKA“
- `crossing`: naziv prelaza; kamere sa istim nazivom stoje zajedno
- `type`: `hls` (video, `.m3u8`), `image` (slika), ili `video` (npr. `.mp4`)
- `refresh`: na koliko sekundi se slika osvežava (samo za `image`)
- `deadSize`: veličina slike „nema signala“ u bajtovima, da se takva kamera sakrije
- `referer`: stranica sa koje kamera inače radi (neki sajtovi to traže)
- `wait`: stranica sa vremenom čekanja (BorderAlarm) za taj prelaz; daje dugme „Čekanje“
- `type: "wait"`: prelaz bez kamere, kartica prikazuje samo čekanje

Aplikacija pri otvaranju spiska sama proverava koje kamere trenutno rade i prikazuje samo njih.

## Svoje kamere na telefonu

U meniju aplikacije: **Dodaj svoju kameru**. One se čuvaju samo na tom telefonu.

## Izvori

- Srbija: AMSS i MUP Srbije, https://kamere.amss.org.rs
- Severna Makedonija: JP za državni putevi, https://roads.org.mk/patna-mreza/video-kameri/
- BiH: AMSRS (gp.satwork.net), BIHAMK
- Hrvatska: HAK, https://www.hak.hr
- Bugarska: Agencija za puteve; Moldavija: Carina
- Čekanje na granicama: https://borderalarm.com

## Tehnički

Java, Android 7.0+ (minSdk 24), Media3 ExoPlayer. APK pravi GitHub Actions
(`.github/workflows/build.yml`) pri svakoj promeni koda i objavljuje ga u Releases.
