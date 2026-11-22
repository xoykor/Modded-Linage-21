.text
.global mod64
mod64:
    cbz  x0, .Lexit64
    ldr  w2, [x0, #1928]
    tbnz w2, #7, .Lexit64
    mov  w3, #0x1e
    orr  w2, w2, w3
    str  w2, [x0, #1928]
    mov  w2, #1
    strb w2, [x0, #1924]
.Lexit64:
    ret
