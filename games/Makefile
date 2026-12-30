CC=gcc
CFLAGS=-std=c99 -Wall -Wextra -O2
test: tests.c games.c games.h
	$(CC) $(CFLAGS) -o $@ tests.c games.c -lz -lm
check: test
	./test
lib: games.c games.h
	$(CC) $(CFLAGS) -c games.c -o games.o
clean:
	rm -f test games.o
