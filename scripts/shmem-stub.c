#include <errno.h>

long libandroid_shmget(void) { errno = ENOSYS; return -1; }
long libandroid_shmat(void) { errno = ENOSYS; return -1; }
long libandroid_shmdt(void) { errno = ENOSYS; return -1; }
long libandroid_shmctl(void) { errno = ENOSYS; return -1; }
long libandroid_shmat_fd(void) { errno = ENOSYS; return -1; }
long libandroid_shmdt_fd(void) { errno = ENOSYS; return -1; }
