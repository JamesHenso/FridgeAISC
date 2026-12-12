# Release / signing policy

- PR CI tạo **debug APK** cho reviewer; không dùng keystore secrets.
- `assembleRelease` có R8 và resource shrinking, **unsigned** nếu chưa có đủ bốn signing values. Unsigned APK không cài như bản phát hành đã ký.
- `keystore.properties.example` là template. Tạo `keystore.properties` ở local, gitignored; không commit `*.jks` / credential.
- CI signed release chỉ nên thêm sau khi owner phê duyệt nơi giữ credentials, quyền truy cập, versioning và distribution; **hiện chưa tự động publish**.
- Một bản release cần versionCode increment, changelog, tested signed AAB/APK trên thiết bị, kiểm tra shrinker / network / auth / OCR, ký và checksum artifacts.
- Không upload signing key vào artifacts, build logs, issue hay chat công khai.

Ví dụ lệnh local khi đã có keystore đúng:

```bash
./gradlew assembleRelease
```

Nếu cấu hình signing thiếu một số field, Gradle cảnh báo và để release unsigned. Kiểm tra chữ ký của file output trước khi phát hành.
