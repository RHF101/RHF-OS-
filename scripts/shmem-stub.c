#include <errno.h>
#include <stddef.h>

int shmget(int key, size_t size, int flags) { errno = ENOSYS; return -1; }
void *shmat(int id, const void *addr, int flags) { errno = ENOSYS; return (void *)-1; }
int shmdt(const void *addr) { errno = ENOSYS; return -1; }
int shmctl(int id, int cmd, void *buf) { errno = ENOSYS; return -1; }
