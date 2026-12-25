""""Yorgun musun?" widget'ının sebep, soru ve olasılık tabloları. Çalıştır: python3 native/gen_why_tables.py -> WhyTables.java

Sayıların hepsi elle verilmiş TAHMİN, ölçüm değil. C: sebep (grup, ad, başlangıç ağırlığı).
Q: soru (metin, sol kart, sağ kart, varsayılan (sol, sağ, ikisi de değil), sebebe özel olanlar).
D: telefonun gördüğü işaret (varsayılan görülme olasılığı, sebebe özel olanlar).
Soru ve sebep anahtarları kayıtlarda durur: adlarını değiştirme, yenisini ekle.
"""
import os

C = {'uykusuz':('uyku','Kısa uyku',15),'bolunmus':('uyku','Bölünen uyku',5),'agir':('yuru','Ağır ya da tatlı yemek',8),'ac':('ye','Açlık',5),'su':('su','Susuzluk',4),'kafein':('kafein','Kafeini atlamak',4),
'oturma':('yuru','Uzun oturmak',9),'yorma':('dinlen','Bedeni yormak',5),'isik':('isik','Loş ortam',6),'havasiz':('hava','Havasız ya da sıcak ortam',5),'soguk':('dinlen','Soğuktan sıcağa girmek',3),
'ekran':('mola','Ekranda oyalanmak',7),'odak':('mola','Uzun odaklanma',6),'dusunce':('yaz','Bir konuya takılmak',10),'sikinti':('degistir','Sıkılmak',5),'kalabalik':('sessiz','Kalabalık ve gürültü',3)}
SLEEPY = ['uykusuz','bolunmus','agir','soguk','havasiz','isik']
HEAD = ['odak','ekran','dusunce','sikinti']
Q = {
'hal':('Hangisi daha yakın?','Uykum var','Kafam dolu',(.40,.25,.35),{**{c:(.75,.08,.17) for c in SLEEPY},'odak':(.15,.68,.17),'ekran':(.25,.55,.2),'dusunce':(.08,.77,.15),'sikinti':(.3,.25,.45),'yorma':(.35,.05,.6),'oturma':(.45,.2,.35),'kalabalik':(.15,.5,.35)}),
'suphe':('Hangisi daha olası?','Yediğim, içtiğim','Bulunduğum yer',(.12,.12,.76),{'agir':(.77,.05,.18),'ac':(.77,.05,.18),'su':(.68,.08,.24),'kafein':(.70,.06,.24),'isik':(.05,.72,.23),'havasiz':(.04,.78,.18),'soguk':(.06,.66,.28),'kalabalik':(.04,.62,.34)}),
'yemek':('Yemekte hangisi var?','Ağır ya da tatlı yedim','Karnım aç',(.20,.15,.65),{'agir':(.79,.04,.17),'ac':(.04,.79,.17)}),
'icecek':('İçecekte hangisi eksik?','Su','Kahve, çay',(.20,.12,.68),{'su':(.77,.07,.16),'kafein':(.10,.73,.17)}),
'hareket':('Son iki saatte?','Hep oturdum','Bedenimi yordum',(.39,.12,.49),{'oturma':(.81,.04,.15),'yorma':(.06,.80,.14),'ekran':(.60,.06,.34),'odak':(.60,.06,.34)}),
'yer':('Bulunduğun yer nasıl?','Havasız ya da sıcak','Loş, karanlık',(.12,.16,.72),{'havasiz':(.78,.06,.16),'isik':(.08,.75,.17),'soguk':(.35,.1,.55)}),
'ugras':('Son bir saatte?','Ekranda oyalandım','Bir işe odaklandım',(.26,.20,.54),{'ekran':(.79,.07,.14),'odak':(.07,.79,.14),'oturma':(.38,.30,.32),'sikinti':(.45,.10,.45)}),
'zihin':('Kafanda hangisi var?','Bir şeye takıldım','Canım sıkılıyor',(.17,.12,.71),{'dusunce':(.78,.07,.15),'sikinti':(.08,.76,.16),'odak':(.25,.06,.69)}),
'uyku':('Son uykun nasıldı?','Az uyudum','Sık uyandım',(.17,.12,.71),{'uykusuz':(.74,.12,.14),'bolunmus':(.15,.71,.14)}),
'azonce':('Az önce ne oldu?','Soğuktan geldim','Kalabalıktan çıktım',(.08,.08,.84),{'soguk':(.78,.05,.17),'kalabalik':(.04,.78,.18)}),
}
D = {'uyku_kisa':(.25,{'uykusuz':.75,'bolunmus':.3}),'gece_uyanik':(.12,{'bolunmus':.75}),'az_adim':(.35,{'oturma':.85,'ekran':.6,'odak':.65,'sikinti':.55,'yorma':.08,'soguk':.1}),
'cok_hareket':(.1,{'yorma':.75,'soguk':.45,'oturma':.02}),'oda_los':(.3,{'isik':.8}),'disari_soguk':(.35,{'soguk':.9}),'ekran_acik':(.35,{'ekran':.75,'odak':.5,'sikinti':.55,'soguk':.1})}

def java():
    cs, qs, ds = list(C), list(Q), list(D)
    n = lambda v: f"{v:.4f}".rstrip("0").rstrip(".")
    arr = lambda v: "{" + ", ".join(v) + "}"
    s = lambda v: '"' + v + '"'

    def row(c, q):
        p = [max(.01, x) for x in Q[q][4].get(c, Q[q][3])]
        return arr(n(x / sum(p)) for x in p)

    out = ["package com.ozkan.widgets.why;", "", "/** native/gen_why_tables.py üretir, elle değiştirme. Olasılıkların hepsi tahmin. */", "final class WhyTables {", "    private WhyTables() {}", ""]
    out.append("    static final String[] CAUSE = " + arr(map(s, cs)) + ";")
    out.append("    static final String[] NAME = " + arr(s(C[c][1]) for c in cs) + ";")
    out.append("    static final double[] WEIGHT = " + arr(n(C[c][2]) for c in cs) + ";")
    out.append("    static final String[] QUESTION = " + arr(map(s, qs)) + ";")
    out.append("    /** Soru, sol kart, sağ kart. */")
    out.append("    static final String[][] TEXT = {\n        " + ",\n        ".join(arr(map(s, Q[q][:3])) for q in qs) + "};")
    out.append("    /** [soru][sol, sağ, ikisi de değil]: sebep bilinmezken. */")
    out.append("    static final double[][] USUAL = " + arr(arr(map(n, Q[q][3])) for q in qs) + ";")
    out.append("    /** [sebep][soru][sol, sağ, ikisi de değil] */")
    out.append("    static final double[][][] ANSWER = {\n        " + ",\n        ".join(arr(row(c, q) for q in qs) for c in cs) + "};")
    out.append("    static final String[] SIGN = " + arr(map(s, ds)) + ";")
    out.append("    static final double[] SIGN_USUAL = " + arr(n(D[d][0]) for d in ds) + ";")
    out.append("    /** [sebep][işaret]: işaretin görülme olasılığı. */")
    out.append("    static final double[][] SEEN = {\n        " + ",\n        ".join(arr(n(min(.99, max(.01, D[d][1].get(c, D[d][0])))) for d in ds) for c in cs) + "};")
    return "\n".join(out + ["}", ""])


if __name__ == "__main__":
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "android", "java", "why", "WhyTables.java")
    with open(path, "w", encoding="utf-8") as f:
        f.write(java())
    print("ok", len(C), "sebep", len(Q), "soru")
