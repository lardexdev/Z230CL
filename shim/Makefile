CC ?= cc
CFLAGS ?= -std=c99 -Wall -Wextra -O2

test: tests/test_shim.c z230_shim.c z230_shim.h
	$(CC) $(CFLAGS) -o $@ tests/test_shim.c z230_shim.c -lm -pthread

check: test
	./test

lib: z230_shim.c z230_shim.h
	$(CC) $(CFLAGS) -c z230_shim.c -o z230_shim.o

clean:
	rm -f test z230_shim.o

.PHONY: check clean
