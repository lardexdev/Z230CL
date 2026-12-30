CC ?= cc
CFLAGS ?= -std=c99 -Wall -Wextra -O2

test: tests/test_shim.c z230_shim.c z230_shim.h
	$(CC) $(CFLAGS) -o $@ tests/test_shim.c z230_shim.c -lm -pthread

check: test test_media
	./test
	./test_media

test_media: tests/test_media.c z230_shim.c z230_media_traps.c z230_shim.h ../runtime/z230_media.h ../runtime/guest.h
	$(CC) $(CFLAGS) -o $@ tests/test_media.c z230_shim.c z230_media_traps.c -lm -pthread

lib: z230_shim.c z230_shim.h
	$(CC) $(CFLAGS) -c z230_shim.c -o z230_shim.o

clean:
	rm -f test test_media z230_shim.o

.PHONY: check clean
