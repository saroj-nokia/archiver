/* gozstd's prebuilt libzstd references glibc's qsort_r, which Android's libc only has from API 36.
 * It is used by zstd's dictionary *trainer*, never when decompressing a payload; this heapsort just satisfies the linker on Android 12-15. */
#include <stddef.h>

typedef int (*cmp_t)(const void *, const void *, void *);

static void swap(char *a, char *b, size_t n) { while (n--) { char t = *a; *a++ = *b; *b++ = t; } }

static void sift(char *base, size_t n, size_t size, size_t i, cmp_t c, void *arg) {
  for (;;) {
    size_t l = 2 * i + 1, r = l + 1, m = i;
    if (l < n && c(base + l * size, base + m * size, arg) > 0) m = l;
    if (r < n && c(base + r * size, base + m * size, arg) > 0) m = r;
    if (m == i) return;
    swap(base + i * size, base + m * size, size);
    i = m;
  }
}

void qsort_r(void *base, size_t n, size_t size, cmp_t c, void *arg) {
  char *b = base;
  if (n < 2) return;
  for (size_t i = n / 2; i-- > 0;) sift(b, n, size, i, c, arg);
  for (size_t e = n - 1; e > 0; e--) { swap(b, b + e * size, size); sift(b, e, size, 0, c, arg); }
}
