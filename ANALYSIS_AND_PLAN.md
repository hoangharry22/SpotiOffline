# SpotiOffline – Sona analysis & plan

## 1. Sona là gì

Sona ([LhacenMed/Sona](https://github.com/LhacenMed/Sona)) là trình phát nhạc ngoại tuyến cho Android, viết bằng **Kotlin + Jetpack Compose (Material 3 Expressive)**, dùng **Media3/ExoPlayer, Room, Hilt, DataStore, Coil 3, Navigation3**, minSdk 26.

- Quy mô: khoảng **180.000 dòng Kotlin**, 8 module `core` và 17 module `feature`.
- **Giấy phép GPL-3.0**: nếu bạn sao chép code của Sona, app SpotiOffline cũng phải là GPL-3.0 (công khai mã nguồn khi phát hành, giữ ghi công). Nếu muốn giấy phép khác thì chỉ nên *tham khảo* cách làm rồi tự viết lại.

Sona làm được rất nhiều thứ nhưng **không gọn nhẹ**: có trình tải yt-dlp/NewPipe, trình phát video kèm FFmpeg, vault mã hoá, sao lưu lên Google Drive, Firebase, tự cập nhật… Muốn có app gọn nhẹ thì phải cắt mạnh.

## 2. Đánh giá từng module

| Module | Dòng | Kết luận | Ghi chú |
|---|---|---|---|
| `core/model` | 1,6k | ✅ **Dùng lại** | Track, Album, Artist, Playlist, RepeatMode, sort… Bỏ các file Video*, Download, VideoSite. |
| `core/common` | 1,6k | ✅ Dùng lại | Tiện ích dùng chung. |
| `core/database` | 3,6k | ✅ **Dùng lại, cần rút gọn** | Room: Track/Album/Artist/Genre/Playlist/Queue/Listen/PlayStats/Lyrics. Bỏ entity Video*, Download*, OnlineHeatmap, MediaHash. **Khởi tạo lại migration từ v1** (bỏ 44 schema cũ). |
| `feature/scanner` | 1,9k | ✅ **Lõi quan trọng nhất** | `MediaStoreQuerier`, `MediaStoreChangeObserver` (tự đồng bộ khi file thay đổi), `ManualFileWalker`, tách nghệ sĩ/album (`ArtistCredits`, `AlbumCredits`). Cần gỡ phụ thuộc `downloader` và `VideoExtras`. |
| `feature/playback` | 6,6k | ✅ **Lõi quan trọng nhất** | `PlaybackService` (MediaSessionService), `PlaybackController`, `SavedQueue` (khôi phục hàng đợi), `SleepTimer`, `Crossfade`, `SonaEqualizer`, `PlayHistoryRecorder`, `HeadsetTaps`, notification. Cần bỏ Video*, Vault*, `LiveDownloadSources`. |
| `core/data` | 6,7k | ✅ Dùng phần lớn | `LibraryRepository`, `SearchIndex`, playlist M3U, **parser lyrics LRC/TTML/QRC**, thống kê nghe, sort. Có thể bỏ JapaneseTokenizer (kuromoji rất nặng), fingerprint, phần phụ đề. |
| `core/datastore` | 3,3k | ⚠️ Dùng có chọn lọc | Rất nhiều cài đặt; chỉ giữ cái cần. |
| `feature/equalizer` | 1k | ✅ Dùng lại | Nhỏ, độc lập. |
| `core/designsystem` | 19,7k | ⚠️ Tham khảo | Mang phong cách Material Expressive, **không giống Spotify**. Lấy các phần như `FastScroller`, cover art, theme lấy màu từ ảnh bìa (palette), còn lại tự viết UI kiểu Spotify. |
| `feature/library`, `feature/player` | 25k | ⚠️ Tham khảo logic, viết lại UI | ViewModel, multi-select, queue kéo thả (reorderable), màn lyrics đáng học. |
| `core/navigation` | 1,7k | ⚠️ Tuỳ chọn | Navigation3, có thể dùng lại. |
| `feature/tageditor` | 8,3k | ⏳ Để sau | Hay nhưng không thuộc lõi. |
| `downloader`, `download`, `video`, `vault`, `core/vault`, `backup`, `update`, `feedback`, `debug`, `onboarding`, `explorer`, `settings` | ~75k | ❌ **Bỏ** | Lý do chính khiến app nặng (yt-dlp, NewPipe, FFmpeg/NextLib, Tink, Firebase, Play Services). |

**Lưu ý về phụ thuộc:** `scanner`, `playback`, `player` hiện đang import `core:downloader` và `core:vault`. Đây là phần việc đầu tiên khi tách lõi: gỡ hết các chỗ import đó.

**Kết quả dự kiến:** phần lõi giữ lại khoảng 20–25k dòng (khoảng 12–14% repo gốc). APK arm64 ước khoảng 6–10 MB, so với vài chục MB của Sona.

## 3. Kiến trúc đề xuất cho SpotiOffline

```
app/                      MainActivity, theme Spotify, nav shell (bottom bar + mini player)
core/model                (từ Sona, đã rút gọn)
core/common               (từ Sona)
core/database             (từ Sona, schema mới v1)
core/data                 (từ Sona: repository, search, lyrics, m3u, stats)
core/datastore            (viết gọn lại)
core/ui                   design system kiểu Spotify (MỚI)
feature/scanner           (từ Sona)
feature/playback          (từ Sona, chỉ còn audio)
feature/home | search | library | player | settings   (UI MỚI)
```

Thư viện giữ lại: Compose, Material3, Media3 (exoplayer + session), Room, Hilt, DataStore, Coil, Palette, reorderable. Thư viện bỏ: yt-dlp, NewPipe, NextLib/FFmpeg, kuromoji, Tink, Firebase, Play Services, WebKit.

## 4. Giao diện kiểu Spotify (tự thiết kế, không dùng logo hay thương hiệu Spotify)

- Nền tối `#121212`, thẻ `#181818`/`#282828`, màu nhấn xanh lá (có thể đổi) và font không chân đậm.
- **Bottom bar 3 tab:** Trang chủ, Tìm kiếm, Thư viện. Mini player nổi phía trên bottom bar, có thanh tiến trình mảnh.
- **Trang chủ:** lời chào theo giờ, lưới 6 ô "nghe gần đây", các hàng ngang (Hay nghe nhất, Album mới thêm, Mix theo nghệ sĩ, Nghe lại).
- **Tìm kiếm:** lưới thẻ thể loại nhiều màu, kết quả tức thì chia theo bài, nghệ sĩ, album, playlist.
- **Thư viện:** chip lọc (Playlist, Album, Nghệ sĩ, Thư mục), chuyển giữa dạng danh sách và lưới.
- **Màn album/playlist:** header gradient lấy màu từ ảnh bìa, nút Play tròn lớn, ảnh bìa thu nhỏ dần khi cuộn.
- **Full player:** nền gradient theo ảnh bìa, vuốt bìa để đổi bài, lyrics dạng thẻ phía dưới, mở toàn màn hình được.

## 5. Tính năng đề xuất thêm

**Ưu tiên cao (gần như bắt buộc)**
1. **Home thông minh offline**: Daily Mix tự sinh từ lịch sử nghe, gom theo nghệ sĩ/thể loại. Sona đã có `Taste`/`TasteShuffle` để dựa vào.
2. **Thống kê nghe kiểu "Wrapped"** theo tháng/năm, dùng `ListeningStats` có sẵn.
3. **Lyrics đồng bộ** (LRC nhúng hoặc file `.lrc` cạnh bài hát), dùng parser có sẵn.
4. **Gapless + crossfade + chuẩn hoá âm lượng (ReplayGain)**.
5. **Hẹn giờ tắt**, kể cả tuỳ chọn "dừng khi hết bài".
6. **Widget màn hình chính** và **Android Auto** (Media3 hỗ trợ gần như sẵn).

**Ưu tiên trung bình**
7. **Smart playlist** theo luật (ví dụ: thể loại = Rock, nghe hơn 5 lần, thêm trong 30 ngày).
8. **Tốc độ phát và nhớ vị trí** cho audiobook/podcast offline (Sona có `ResumePositionRecorder`).
9. **Chế độ lái xe / nút lớn**, **điều khiển bằng tai nghe** (`HeadsetTaps`).
10. **Ẩn bài ngắn** (ghi âm, nhạc chuông dưới X giây) và loại trừ thư mục.
11. **Sao lưu cục bộ** playlist và lịch sử ra file JSON, không cần cloud.
12. **Sửa tag cơ bản** (tên, nghệ sĩ, ảnh bìa).

**Tuỳ chọn / về sau**
13. Chia sẻ thẻ lyrics thành ảnh, tương tự "share card" của Spotify.
14. Canvas: video ngắn hoặc ảnh động lặp lại cho bài hát nếu có file đi kèm.
15. Đồng bộ Wi-Fi LAN giữa hai máy.
16. Visualizer âm thanh.

## 6. Kế hoạch thực hiện

| Giai đoạn | Thời gian (1 dev) | Nội dung | Hoàn thành khi |
|---|---|---|---|
| **0. Khởi tạo** | 2–3 ngày | Tạo project Gradle đa module, version catalog gọn, Hilt, CI build. Giấy phép: GPL-3.0 (đã chốt). | `assembleDebug` chạy, app trống mở được. |
| **1. Tách lõi** | 1–1,5 tuần | Copy `model/common/database/data/scanner/playback/equalizer`. Gỡ downloader, vault, video. Tạo lại schema Room v1. Giữ và chạy unit test của Sona. | Quét được thư viện và phát nhạc nền có notification, chưa cần UI. |
| **2. Design system Spotify** | 1 tuần | `core/ui`: màu, typography, card, row, nút Play tròn, header gradient từ palette, shimmer. | Có màn demo các thành phần. |
| **3. Màn hình chính** | 2 tuần | Nav shell + mini player, Library (chip lọc), chi tiết Album/Artist/Playlist, Search, Full player, Queue kéo thả. | Dùng hằng ngày được (MVP). |
| **4. Playlist & Home** | 1 tuần | Tạo/sửa playlist, Yêu thích, Gần đây, Home với các hàng gợi ý và Daily Mix. | Home có nội dung thật. |
| **5. Tính năng nâng cao** | 1,5 tuần | Lyrics, sleep timer, EQ, crossfade/ReplayGain, widget, Android Auto, settings tối giản. | Đủ các tính năng ưu tiên cao. |
| **6. Hoàn thiện** | 1 tuần | Tối ưu (R8, baseline profile, chia APK theo ABI), kiểm tra thư viện 10k bài, Android 8–15, tiếng Việt và tiếng Anh. | Bản release 1.0, APK dưới 10 MB. |

**Tổng:** khoảng 8–10 tuần cho bản 1.0. Các tính năng ưu tiên trung bình và tuỳ chọn làm ở các bản 1.x.

## 7. Rủi ro

- **GPL-3.0**: đã nói ở mục 1, cần quyết định trước khi copy code.
- **Phiên bản rất mới** (AGP 9.1, Kotlin 2.4, compileSdk 37): cần Android Studio mới. Có thể hạ phiên bản nếu muốn ổn định hơn.
- **Quyền truy cập file**: Sona dùng `MANAGE_EXTERNAL_STORAGE`. App chỉ phát nhạc thì chỉ cần `READ_MEDIA_AUDIO`, nhẹ và an toàn hơn.
- **Code gắn chặt với nhau**: playback/scanner phụ thuộc vào video, vault và downloader ở nhiều chỗ, nên giai đoạn 1 có thể kéo dài hơn dự kiến.
