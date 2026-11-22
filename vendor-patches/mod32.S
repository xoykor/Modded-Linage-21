.syntax unified
.thumb
.text
.global mod32
mod32:
    cbz    r0, .Lexit32
    ldr.w  r2, [r0, #1592]
    tst.w  r2, #128
    bne.n  .Lexit32
    orr.w  r2, r2, #0x1e
    str.w  r2, [r0, #1592]
    movs   r2, #1
    strb.w r2, [r0, #1584]
.Lexit32:
    pop.w  {r4, r5, r6, r7, r8, r9, pc}
