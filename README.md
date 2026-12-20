# BSTree-RamReader

JavaFX tabanlı bir orkestratörün iki bağımsız C sürecini yönettiği deneysel sistem programlama projesi.

- **`writer.c` (C1):** `stdin`/`stdout` üzerinden CRD (`ADD` / `DEL` / `QUIT`) komutlarını alır ve kendi heap belleğinde bir Binary Search Tree (BST) yönetir. **`reader.c`'nin varlığından tamamen habersizdir.**
- **`reader.c` (C2):** Windows `OpenProcess` ve `ReadProcessMemory` API'lerini kullanarak `writer.c` sürecinin sanal belleğini dışarıdan okur ve ağaç yapısını Java'ya aktarır.

![BSTree-RamReader Solarized RAM Workbench](docs/screenshots/bstree-ram-workbench.jpg)

## Mimari

```text
                  ┌─────────────────────┐
   CRUD komutu ──►│   Java (JavaFX UI)  │◄── Ağaç yapısı (JSON)
                  └──┬───────────────▲──┘
         stdin/out   │               │ stdin/out / argüman
                     ▼               │
               ┌──────────┐    ┌──────────┐
               │ C1 (CRUD)│    │ C2 (Read)│  (ReadProcessMemory)
               └────┬─────┘    └────▲─────┘
                    │ yazar         │ okur (C1'in C2'den haberi yok)
                    ▼               │
                 [ C1 RAM / Heap (BST) ]
```

## Proje Yapısı

| Dosya | Rol | Durum |
| --- | --- | --- |
| `writer.c` | C1 — `ADD`, `DEL`, `QUIT` komutlarıyla heap üzerinde BST yöneten süreç | Hazır |
| `reader.c` | C2 — Windows `OpenProcess` + `ReadProcessMemory` ile özyinelemeli JSON çıktısı ve `READ`/`QUIT` döngüsü | Hazır |
| `java/` | Maven + JavaFX 17 + Jackson orkestratörü ve Solarized Dark canlı bellek arayüzü | Hazır |
| `.github/workflows/release-windows.yml` | GitHub Actions — statik GCC + `jpackage` ile JDK'sız taşınabilir Windows `.zip` yayını | Hazır |

## Yol Haritası

- [x] **Adım 1:** `writer.c` (C1) — BST `ADD` / `DEL` / `QUIT` stdin/stdout protokolü ve `READY <pid> <root_ptr>` yayını
- [x] **Adım 2:** `reader.c` (C2) — `ReadProcessMemory` ile bellekten ağaç okuma, özyinelemeli JSON çıktısı ve `READ`/`QUIT` döngüsü
- [x] **Adım 3:** Java orkestrasyon köprüsü (`ProcessBuilder` + Jackson)
- [x] **Adım 4:** Ağaca göre dinamik ölçeklenen (Auto-Fit) Solarized Dark JavaFX arayüzü
- [x] **Adım 5:** `jpackage` ile JDK gerektirmeyen taşınabilir Windows paketi ve otomatik GitHub Releases yayını

## İndir ve Çalıştır (JDK Gerektirmez — Windows x64)

1. GitHub **Releases** sayfasından `BSTree-RamReader-win64.zip` dosyasını indir.
2. Zip içeriğini herhangi bir klasöre çıkar.
3. `BSTree-RamReader.exe` dosyasına çift tıkla (JDK, JavaFX veya GCC kurulu olması gerekmez; gömülü JRE ve statik derlenmiş `writer.exe` / `reader.exe` paketin içindedir).

## Derleme ve Test (Windows / MinGW-w64 / UCRT64 GCC)

```powershell
# C1 (Writer) derleme
gcc -Wall -Wextra writer.c -o writer.exe

# C2 (Reader) derleme
gcc -Wall -Wextra reader.c -o reader.exe
```

`writer.exe` başlatıldığında ilk satırda kendi PID'ini ve `&root` adresini yayınlar:

```text
READY <pid> 0x<root_ptr_adresi>
ADD 50
OK
ADD 30
OK
DEL 50
OK
QUIT
BYE
```
