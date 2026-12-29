import "./PageColors.scss";

const HUES = ["blue", "teal", "violet", "brown", "rose", "green"]

// Turuncu ve kırmızı uyarılara ayrıldı.
// Sıradaki rengin sınıfı; aynı sıra her yerde aynı rengi verir.
export const hueClass = (index) => `hue-${HUES[Math.max(index, 0) % HUES.length]}`
