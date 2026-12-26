# Icy Tower Duo (Android)

Orijinal **Icy Tower (v1.3 / v1.4)**'ın 1'e 1 fiziğiyle geliştirilmiş, modern ve canlı HD grafiklere sahip, **Wi-Fi / Hotspot Oda Kurmalı Canlı Split-Screen** Android oyunu.

## Android APK İndir (v1.0.0)
- **Direkt İndir:** [IcyTowerDuo-v1.0.apk](https://github.com/Unhindered/icy-tower-duo/raw/v1.0.0/release/IcyTowerDuo-v1.0.apk) (73 KB, Android 8.0–15, imzalı)
- **Kurulum:** APK dosyasını her iki Android telefona indirin, dokunup *Bilinmeyen kaynaklardan kurulum* iznini onaylayarak kurun.

## Özellikler
- **1'e 1 Orijinal Icy Tower Fiziği (60 Hz sabit adım)**:
  - Yatay hız arttıkça zıplama yüksekliği artar (durarak 1 kat, koşarak 2–3 kat, duvar sekmesi zinciriyle maksimum 5 kat).
  - Havada yön değiştirme (mid-air steering) ve **Duvar Sekmesi (Wall Bounce)** hız çarpanı.
  - Ghost-floor hatasını engelleyen sürekli çarpışma kontrolü (swept collision) + **Rejump** (zıplamaya basılı tutarak kesintisiz kombo).
  - Bire bir **Kombo Sistemi**: 3 saniyelik sıvı kombo barı, en az 2 zıplamada 4+ kat için $N^2$ puan bonusu ve tüm orijinal bildirimler (`GOOD!`, `SWEET!`, `GREAT!`, `SUPER!`, `WOW!`, `AMAZING!`, `EXTREME!`, `FANTASTIC!`, `SPLENDID!`, `NO WAY!`).
  - **Hurry-Up Alarm Saati**: 5. katta başlar, her 30 saniyede bir kule hızı artar, 5. seviyede saat kırılır.
- **11 Modern HD Kat Teması**: Her 100 katta değişen Taş, Buzlu Taş, Ahşap, Çelik, Radyoaktif, Kemik, Sarmaşık, Retro Bloklar, Bulut, Gökkuşağı ve Yıldız temaları.
- **Oda Kur & Canlı Split-Screen (2 Telefon — Sunucusuz Wi-Fi / Hotspot)**:
  - **Oda Kur**: 4 haneli oda kodu üretir ve aynı Wi-Fi/Hotspot ağında otomatik yayın yapar.
  - **Odaya Katıl**: Açık odaları tek tıkla listeler (gerekirse manuel IP girişi de mevcut).
  - İki telefon **aynı kule tohumu (seed)** ile bire bir aynı platformlarda canlı yan yana **Split-Screen** kapışır.
  - 3 mod: **Klasik Düello**, **100 Kat Yarışı**, **2 Dk Skor Kapışması** + anında **Tekrar Oyna** ve seri skoru takibi.
- **Ek Modlar**: Tek Kişilik Klasik Mod (kişisel rekorlar ve `F`–`*****` rütbe sistemi) + Aynı Ekranda 2 Kişilik Split-Screen.
- **Sıfır Harici Dosya**: Tüm efektler ve hareketli synth müzik gerçek zamanlı sentezlenir.

## Derleme
```bash
./build_apk.sh
```
Çıktı: `dist/IcyTowerDuo-v1.0.apk` (Android 8.0+ / API 26–35, APK Signature Scheme v2 & v3 imzalı).
