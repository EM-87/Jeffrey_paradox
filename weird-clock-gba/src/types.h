/* types.h — the two integer widths everything here speaks in. */
#ifndef TYPES_H
#define TYPES_H

typedef unsigned char u8;
typedef signed char s8;
/* A label's letters at most (alarms, reminders); Ñ is two bytes. */
#define LABEL_LEN 12
typedef unsigned short u16;
typedef unsigned int u32;

#endif
