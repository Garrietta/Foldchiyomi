#include <fcntl.h>
#include <linux/input.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
static int fd;
static void ev(int t,int c,int v){struct input_event e;memset(&e,0,sizeof e);e.type=t;e.code=c;e.value=v;if(write(fd,&e,sizeof e)<0)_exit(2);}
/* touch <device> <x> <y> <dx> <moves> <microseconds between them> */
int main(int n,char**a){
  int x=atoi(a[2]),y=atoi(a[3]),d=atoi(a[4]),m=atoi(a[5]),g=atoi(a[6]);
  fd=open(a[1],O_WRONLY);if(fd<0)return 1;
  ev(EV_ABS,ABS_MT_SLOT,0);ev(EV_ABS,ABS_MT_TRACKING_ID,77);ev(EV_KEY,BTN_TOUCH,1);ev(EV_ABS,ABS_MT_POSITION_X,x);ev(EV_ABS,ABS_MT_POSITION_Y,y);ev(EV_ABS,ABS_MT_PRESSURE,50);ev(EV_SYN,SYN_REPORT,0);
  for(int i=1;i<=m;i++){usleep(g);ev(EV_ABS,ABS_MT_POSITION_X,x+(long)d*i/m);ev(EV_SYN,SYN_REPORT,0);}
  usleep(g);ev(EV_ABS,ABS_MT_TRACKING_ID,-1);ev(EV_KEY,BTN_TOUCH,0);ev(EV_SYN,SYN_REPORT,0);return 0;}
