# ChunkBot

**[English guide](README.md)** · [Eklentiyi indir](https://github.com/vacb1r/ChunkBot/releases/latest) · [Yapılandırma](src/main/resources/config.yml)

Çiftliğinin yanında bir AFK botu oluştur, ekipmanını ver ve ne zaman kapanacağını envanterden ayarla. ChunkBot **Paper 26.2** ve **Java 25** ile sunucuda çalışır. Oyuncuların mod kurması gerekmez.

![Paper 26.2 sunucusunda Luna, Atlas ve Orion](docs/screenshots/hero.png)

## İlk botunu oluştur

1. Botun duracağı yere geç ve bakmasını istediğin yöne dön.
2. `/bot oluştur Atlas` yaz. Sandık simgesine tıklayarak botun zırhını giydir, iki eline eşya ver veya 27 yuvalı çantasını doldur. Envanteri kapattığında değişiklikler kaydedilir.
3. Saate sol tıklayarak 30 dakika, 1, 2, 4 veya 8 saat seç. Sağ tıklayarak zamanlayıcıyı kaldırabilirsin.
4. `/bot` ile listeyi aç. Botun kafasına sol tıklayarak ayarlara gir, sağ tıklayarak botu aç veya kapat. Zümrüt bloğuna sol tıklarsan yeni bota otomatik ad verilir. Sağ tıklarsan adı sohbete yazabilirsin. Vazgeçmek için `iptal` yaz.

Menüler, mesajlar ve Tab önerileri her oyuncunun Minecraft diline göre değişir. Oyun dili Türkçeyse Türkçe, diğer dillerde ve sunucu konsolunda İngilizce kullanılır. Dil değiştirince menüyü yeniden açman yeterli. Türkçe ve İngilizce komutlar her zaman çalışır. `/bot oluştur` yerine `/bot olustur` da yazabilirsin.

## Oyun içi görüntüler

| Bot listesi | Bot ayarları |
| --- | --- |
| [![Bot listesi](docs/screenshots/tr-list.png)](docs/screenshots/tr-list.png) | [![Atlas ve oyuncuya bakma ayarı](docs/screenshots/tr-settings.png)](docs/screenshots/tr-settings.png) |
| **Ekipman ve çanta** | **Kapanma zamanlayıcısı** |
| [![İki el, zırh ve 27 çanta yuvası](docs/screenshots/tr-equipment.png)](docs/screenshots/tr-equipment.png) | [![Zamanlayıcı seçenekleri](docs/screenshots/tr-timer.png)](docs/screenshots/tr-timer.png) |

Ayarlardan otomatik saldırı ve eşya kullanma aralıklarını değiştirebilirsin. Yerden eşya toplama, yaratıkların botu hedef alması, görünmezlik ve yakındaki oyunculara bakma seçeneklerini her bot için ayrı yönetebilirsin.

## Kurulum ve güncelleme

1. Sunucuyu durdur. Güncelleme yapıyorsan `bots.yml` ve `config.yml` dahil `plugins/ChunkBot/` klasörünü yedekle.
2. Eski ChunkBot JAR dosyasını `plugins/` klasöründen çıkar. [Yeni sürümün JAR dosyasını](https://github.com/vacb1r/ChunkBot/releases/latest) aynı klasöre koy. Eski dosya `ChunkBot-1.0.0.jar` adını taşıyabilir. Klasörde eklentinin tek kopyası olmalı.
3. Paper’ı başlat. Oyunculara açmadan önce `plugins/ChunkBot/config.yml` ayarlarını gözden geçir. Değişikliklerden sonra konsolda `bot reload` çalıştır. Yapılandırma sürümü 1’den geçiyorsan bot sınırlarını tekrar kontrol et.
4. Oyunda `/bot yardım` yaz. ChunkBot, Minecraft’ın sürüme özgü sunucu kodunu kullanır. **Paper 26.2 build 135** üzerinde test edildi. Sunucu sürümünü değiştirmeden önce uyumluluğu kontrol et.

> [!IMPORTANT]
> Aktif botlar sunucuda oyuncu yeri kaplar. `limits.max-active-total` değerini `max-players` sınırının altında tut ve gerçek oyunculara yeterli yer ayır. Yeniden başlatınca botlar sunucuyu doldurursa konsoldan `bot stopall` çalıştır. Otomatik geri yüklemeyi kapatmak için `lifecycle.restore-active-on-startup` değerini `false` yap.

### Yetkiler ve sınırlar

| Ayar | Varsayılan | Etkisi |
| --- | --- | --- |
| `chunkbot.use` | Herkes | Bot komutlarını kullanma |
| `chunkbot.admin` | Operatörler | Tüm botları yönetme, ışınlanma, ayarları yenileme ve sınırları aşma |
| `permissions.op-only` | `false` | `true` olursa komutları yalnızca operatörler ve yöneticiler kullanabilir |
| `permissions.shared-control` | `true` | Oyuncular birbirlerinin botlarını yönetebilir, eşyalarını alabilir ve botları silebilir. Herkese açık sunucularda `false` önerilir. |
| `permissions.allow-teleport-for-all` | `false` | Varsayılan olarak yalnızca operatörler ve yöneticiler botlara ışınlanabilir |
| `limits.max-active-total` | `-1` | Toplam aktif bot sayısı, başlangıçta sınırsız |
| `limits.max-saved-per-player` | `-1` | Oyuncu başına kayıtlı bot sayısı, başlangıçta sınırsız |

## Komutlar

`/bot` yerine `/chunkbot`, `/afknpc` veya `/npcbot` da kullanılabilir. Örneklerdeki `Atlas` yerine kendi botunun adını yaz. Oyuncu görünümleri Mojang’ın profil servislerinden alınır.

| Komut | İşlev |
| --- | --- |
| `/bot` · `/bot yardım` | Listeyi veya yardımı aç |
| `/bot oluştur [ad] [skin]` | Bulunduğun yerde bot oluştur |
| `/bot düzenle Atlas` · `/bot Atlas` | Ayarları aç |
| `/bot çanta Atlas` | Ekipmanı ve çantayı düzenle |
| `/bot aç Atlas` · `/bot kapat Atlas` | Botu başlat veya durdur |
| `/bot taşı Atlas` · `/bot ışınlan Atlas` | Botu yanına getir veya bota git |
| `/bot hedef Atlas` · `/bot görünmez Atlas` | Yaratıkların hedef almasını veya görünmezliği açıp kapat |
| `/bot skin Atlas <oyuncu>` | Oyuncunun görünümünü uygula |
| `/bot sil Atlas` | Botu hemen sil. Menüden silerken onay istenir. |
| `/bot hepsinikapat` | Yönetebildiğin tüm botları durdur |
| `/bot yenile` | Yönetici olarak ayarları yeniden yükle |

## Kaynak koddan derleme

JDK 25 ile PowerShell’de `.\gradlew.bat clean build`, Linux veya macOS’ta `./gradlew clean build` çalıştır. JAR dosyası `build/libs/` altında oluşur. Derleme sırasında [Türkçe ve İngilizce metinlerin](src/main/resources/lang) anahtarları ve biçimlendirme parametreleri karşılaştırılır. Yalnızca çevirileri kontrol etmek için `./gradlew checkTranslations` çalıştırabilirsin.
