package com.deepseek.android.ui.chat.math

/**
 * 生成文件：**不要手改**。由 `tools/gen_math_symbols.py` 从官方 App 自带
 * `assets/org/scilab/forge/jlatexmath/`（TeXSymbols.xml 与 fonts 下的 map.xml）生成。
 *
 * 每行 `名字 字体 码位 类别`；类别沿用 TeX 原子类（决定二元/关系算符两侧的间距）。
 * 只保留我们打包了的字体，否则码位会画到错误的字形槽位。
 */
internal object MathSymbols {

    private val RAW = """
Bbbk BB 124 o
Box AM 164 o
Bumpeq AM 109 r
Cap AM 101 b
Cup AM 100 b
Delta RM 162 o
Diamond AM 167 r
Downarrow SY 43 r
Finv BB 96 o
Game BB 97 o
Gamma RM 161 o
Im SY 61 o
Lambda RM 164 o
Leftarrow SY 40 r
Leftrightarrow SY 44 r
Lleftarrow AM 87 r
Lsh AM 193 r
Omega RM 172 o
P SY 123 o
Phi RM 169 o
Pi RM 166 o
Psi RM 170 o
Re SY 60 o
Relbar RM 61 r
Rightarrow SY 41 r
Rrightarrow AM 86 r
Rsh AM 194 r
S SY 120 o
Sigma RM 167 o
Subset AM 98 r
Supset AM 99 r
Theta RM 163 o
Uparrow SY 42 r
Updownarrow SY 109 r
Upsilon RM 168 o
Vdash AM 176 r
Vert SY 107 o
Vvdash AM 177 r
Xi RM 165 o
acute RM 182 a
aleph SY 64 o
alpha MI 174 o
amalg SY 113 b
angle AM 92 o
approx SY 188 r
approxeq BB 117 r
ast SY 164 b
asymp SY 179 r
backepsilon BB 196 r
backprime AM 56 o
backsim AM 118 r
backsimeq AM 119 r
backslash SY 110 o
bar RM 185 a
barwedge AM 90 b
because AM 42 r
beta MI 175 o
beth BB 105 o
between AM 71 r
bigcap EX 84 O
bigcirc SY 176 b
bigcup EX 83 O
bigodot EX 74 O
bigoplus EX 76 O
bigotimes EX 78 O
bigsqcup EX 70 O
bigstar AM 70 o
biguplus EX 85 O
bigvee EX 87 O
bigwedge EX 86 O
blacklozenge AM 168 o
blacksquare AM 165 o
blacktriangle AM 78 o
blacktriangledown AM 72 o
blacktriangleleft AM 74 r
blacktriangleright AM 73 r
bot SY 63 o
boxminus AM 175 b
boxplus AM 162 b
boxtimes AM 163 b
bracevert EX 62 o
breve RM 184 a
bullet SY 178 b
bumpeq AM 108 r
cap SY 92 b
cdot SY 162 b
cdotp SY 162 p
centerdot AM 166 b
check RM 183 a
checkmark AM 88 o
chi MI 194 o
circ SY 177 b
circeq AM 36 r
circlearrowleft AM 170 r
circlearrowright AM 169 r
circledS AM 115 o
circledast AM 126 b
circledcirc AM 125 b
circleddash AM 196 b
clubsuit SY 124 o
colon RM 58 r
comma MI 59 p
complement AM 123 o
coprod EX 96 O
cup SY 91 b
curlyeqprec AM 50 r
curlyeqsucc AM 51 r
curlyvee AM 103 b
curlywedge AM 102 b
curvearrowleft BB 120 r
curvearrowright BB 121 r
dagger SY 121 b
daleth BB 107 o
dashv SY 97 r
ddagger SY 122 b
ddot RM 196 a
delta MI 177 o
diagdown BB 194 o
diagup BB 193 o
diamond SY 166 b
diamondsuit SY 125 o
digamma BB 122 o
div SY 165 b
divideontimes BB 62 b
dot RM 95 a
doteqdot AM 43 r
dotplus AM 117 b
doubleacute RM 125 a
doublebarwedge AM 91 b
downarrow SY 35 r
downdownarrows AM 184 r
downharpoonleft AM 188 r
downharpoonright AM 186 r
ell MI 96 o
emptyset SY 59 o
epsilon MI 178 o
eqcirc AM 80 r
eqsim BB 104 r
eqslantgtr AM 49 r
eqslantless AM 48 r
equals RM 61 r
equiv SY 180 r
eta MI 180 o
eth BB 103 o
exists SY 57 o
faculty RM 33 o
fallingdotseq AM 59 r
flat MI 91 o
forall SY 56 o
frown MI 95 r
gamma MI 176 o
ge SY 184 r
geq SY 184 r
geqq AM 61 r
geqslant AM 62 r
gets SY 195 r
gg SY 192 r
ggg AM 111 r
gimel BB 106 o
gnapprox BB 190 r
gneq BB 176 r
gneqq BB 170 r
gnsim BB 182 r
grave RM 181 a
gt MI 62 r
gtrapprox AM 39 r
gtrdot BB 109 b
gtreqless AM 82 r
gtreqqless AM 84 r
gtrless AM 63 r
gtrsim AM 38 r
gvertneqq BB 162 r
hat RM 94 a
hbar BB 126 o
heartsuit SY 126 o
hslash BB 125 o
imath MI 123 o
in SY 50 r
infty SY 49 o
int EX 82 O
intercal AM 124 b
iota MI 182 o
jlatexmatharobase RM 64 o
jlatexmathlapos RM 96 o
jlatexmathring RM 186 a
jlatexmathsharp RM 35 o
jlmEuler MI 101 o
jmath MI 124 o
kappa MI 183 o
lacc SY 102 o
lambda MI 184 o
land SY 94 b
langle SY 104 l
lbrace SY 102 l
lbrack RM 40 l
lceil SY 100 l
ldotp MI 58 p
le SY 183 r
leadsto AM 195 r
leftarrow SY 195 r
leftarrowtail AM 190 r
leftharpoondown MI 41 r
leftharpoonup MI 40 r
leftleftarrows AM 181 r
leftrightarrow SY 36 r
leftrightarrows AM 191 r
leftrightharpoons AM 174 r
leftrightsquigarrow AM 33 r
leftthreetimes AM 104 b
leq SY 183 r
leqq AM 53 r
leqslant AM 54 r
lessapprox AM 47 r
lessdot BB 108 b
lesseqgtr AM 81 r
lesseqqgtr AM 83 r
lessgtr AM 55 r
lesssim AM 46 r
lfloor SY 98 l
lgroup EX 58 l
lhd AM 67 r
lhook MI 44 o
ll SY 191 r
llcorner AM 120 l
lll AM 110 r
lnapprox BB 189 r
lneq BB 175 r
lneqq BB 169 r
lnot SY 58 o
lnsim BB 181 r
looparrowleft AM 34 r
looparrowright AM 35 r
lor SY 95 b
lozenge AM 167 o
lrcorner AM 121 c
lsqbrack RM 91 l
lt MI 60 r
ltimes BB 110 b
lvertneqq BB 161 r
maltese AM 122 o
mapstochar SY 55 r
mathring RM 186 a
measuredangle AM 93 o
mho BB 102 o
mid SY 106 r
minus SY 161 b
mp SY 168 b
mu MI 185 o
multimap AM 40 r
nLeftarrow BB 58 r
nLeftrightarrow BB 60 r
nRightarrow BB 59 r
nVDash BB 51 r
nVdash BB 49 r
nabla SY 114 o
natural MI 92 o
ncong BB 192 r
nearrow SY 37 r
neg SY 58 o
nexists BB 64 o
ngeq BB 164 r
ngeqq BB 184 r
ngeqslant BB 174 r
ngtr BB 166 r
ni SY 51 r
nleftarrow BB 56 r
nleftrightarrow BB 61 r
nleq BB 163 r
nleqq BB 183 r
nleqslant BB 172 r
nless BB 165 r
nmid BB 45 r
normaldot MI 58 o
not SY 54 r
nparallel BB 44 r
nprec BB 167 r
npreceq BB 177 r
nrightarrow BB 57 r
nshortmid BB 46 r
nshortparallel BB 47 r
nsim BB 191 r
nsubseteq BB 42 r
nsubseteqq BB 34 r
nsucc BB 168 r
nsucceq BB 178 r
nsupseteq BB 43 r
nsupseteqq BB 35 r
ntriangleleft BB 54 r
ntrianglelefteq BB 53 r
ntriangleright BB 55 r
ntrianglerighteq BB 52 r
nu MI 186 o
nvDash BB 50 r
nvdash BB 48 r
nwarrow SY 45 r
odot SY 175 b
ogonek RM 197 a
oint EX 72 O
omega MI 33 o
omicron MI 111 o
ominus SY 170 b
oplus SY 169 b
oslash SY 174 b
otimes SY 172 b
owns SY 51 r
parallel SY 107 r
partial MI 64 o
perp SY 63 r
phi MI 193 o
pi MI 188 o
pitchfork AM 116 r
plus RM 43 b
pm SY 167 b
polishlcross RM 195 o
prec SY 193 r
precapprox BB 119 r
preccurlyeq AM 52 r
preceq SY 185 r
precnapprox BB 187 r
precneqq BB 185 r
precnsim BB 179 r
precsim AM 45 r
prime SY 48 o
prod EX 81 O
propto SY 47 r
psi MI 195 o
question RM 63 o
questiondown RM 62 o
racc SY 103 o
rangle SY 105 c
rbrace SY 103 c
rbrack RM 41 c
rceil SY 101 c
rfloor SY 99 c
rgroup EX 59 c
rhd AM 66 r
rho MI 189 o
rhook MI 45 o
rightarrow SY 33 r
rightarrowtail AM 189 r
rightharpoondown MI 43 r
rightharpoonup MI 42 r
rightleftarrows AM 192 r
rightleftharpoons AM 172 r
rightrightarrows AM 182 r
rightsquigarrow AM 195 r
rightthreetimes AM 105 b
risingdotseq AM 58 r
rsqbrack RM 93 c
rtimes BB 111 b
searrow SY 38 r
semicolon RM 59 p
setminus SY 110 b
sharp MI 93 o
shortmid BB 112 r
shortparallel BB 113 r
sigma MI 190 o
sim SY 187 r
simeq SY 39 r
slash MI 61 o
slashdel RM 47 l
smallfrown AM 97 r
smallint SY 115 O
smallsetminus BB 114 b
smallsmile AM 96 r
smile MI 94 r
spadesuit SY 196 o
sphericalangle AM 94 o
sqcap SY 117 b
sqcup SY 116 b
sqrt SY 112 o
sqsubset AM 64 r
sqsubseteq SY 118 r
sqsupset AM 65 r
sqsupseteq SY 119 r
square AM 164 o
star MI 63 b
subset SY 189 r
subseteq SY 181 r
subseteqq AM 106 r
subsetneq BB 40 r
subsetneqq BB 36 r
succ SY 194 r
succapprox BB 118 r
succcurlyeq AM 60 r
succeq SY 186 r
succnapprox BB 188 r
succneqq BB 186 r
succnsim BB 180 r
succsim AM 37 r
sum EX 80 O
supset SY 190 r
supseteq SY 182 r
supseteqq AM 107 r
supsetneq BB 41 r
supsetneqq BB 37 r
surdsign SY 112 o
swarrow SY 46 r
tau MI 191 o
textampersand RM 38 o
textapos RM 39 o
textdollar RM 36 o
textemdash RM 124 o
textendash RM 123 o
textfractionsolidus RM 47 o
textminus RM 45 o
textnormaldot MI 58 p
textpercent RM 37 o
textregistered AM 114 o
therefore AM 41 r
theta MI 181 o
thickapprox BB 116 r
thicksim BB 115 r
tie MI 196 a
tilde RM 126 a
times SY 163 b
to SY 33 r
top SY 62 o
triangle SY 52 o
triangledown AM 79 o
triangleleft MI 47 b
trianglelefteq AM 69 r
triangleq AM 44 r
triangleright MI 46 b
trianglerighteq AM 68 r
twoheadleftarrow AM 180 r
twoheadrightarrow AM 179 r
ulcorner AM 112 l
unlhd AM 69 r
unrhd AM 68 r
uparrow SY 34 r
updownarrow SY 108 r
upharpoonleft AM 187 r
upharpoonright AM 185 r
uplus SY 93 b
upsilon MI 192 o
upuparrows AM 183 r
urcorner AM 113 c
vDash AM 178 r
varDelta MI 162 o
varGamma MI 161 o
varLambda MI 164 o
varOmega MI 172 o
varPhi MI 169 o
varPi MI 166 o
varPsi MI 170 o
varSigma MI 167 o
varTheta MI 163 o
varUpsilon MI 168 o
varXi MI 165 o
varepsilon MI 34 o
varkappa BB 123 o
varnothing BB 63 o
varphi MI 39 o
varpi MI 36 o
varpropto AM 95 r
varrho MI 37 o
varsigma MI 38 o
varsubsetneq BB 195 r
varsubsetneqq BB 38 r
varsupsetneq BB 33 r
varsupsetneqq BB 39 r
vartheta MI 35 o
vartriangle AM 77 r
vartriangleleft AM 67 r
vartriangleright AM 66 r
vdash SY 96 r
vec MI 126 a
vee SY 95 b
veebar AM 89 b
vert SY 106 o
wedge SY 94 b
widehat EX 98 a
widetilde EX 101 a
wp MI 125 o
wr SY 111 b
xi MI 187 o
yen AM 85 o
zeta MI 179 o
| SY 107 o
"""

    class Sym(val font: MathFont, val code: Int, val kind: Kind)

    /** TeX 原子类：只影响间距与上下限，不影响字形。 */
    enum class Kind { ORD, BIN, REL, OPEN, CLOSE, PUNCT, OP, ACC }

    private val kindOf = mapOf(
        'o' to Kind.ORD, 'b' to Kind.BIN, 'r' to Kind.REL, 'l' to Kind.OPEN,
        'c' to Kind.CLOSE, 'p' to Kind.PUNCT, 'O' to Kind.OP, 'a' to Kind.ACC,
        'i' to Kind.ORD,
    )

    val table: Map<String, Sym> by lazy {
        buildMap {
            for (line in RAW.trim().lineSequence()) {
                if (line.isBlank()) continue
                val parts = line.split(' ')
                if (parts.size != 4) continue
                put(
                    parts[0],
                    Sym(MathFont.valueOf(parts[1]), parts[2].toInt(), kindOf[parts[3][0]] ?: Kind.ORD),
                )
            }
        }
    }

    /** 官方 `TeXFormulaSettings.xml` 的「字符 → 符号名」表（ASCII 字符在 TeX 编码里不在原位）。 */
    private val CHARS_RAW = """
33 faculty
35 jlatexmathsharp
39 textapos
40 lbrack
41 rbrack
42 ast
43 plus
44 comma
45 minus
46 normaldot
47 slash
58 colon
59 semicolon
60 lt
61 equals
62 gt
63 question
91 lsqbrack
93 rsqbrack
96 jlatexmathlapos
123 lbrace
124 vert
125 rbrace
163 mathsterling
165 yen
167 S
171 guillemotleft
174 textregistered
181 textmu
182 P
187 guillemotright
191 questiondown
945 alpha
946 beta
947 gamma
948 delta
949 varepsilon
950 zeta
951 eta
952 theta
953 iota
954 kappa
955 lambda
956 mu
957 nu
958 xi
959 omicron
960 pi
961 rho
962 varsigma
963 sigma
964 tau
965 upsilon
966 varphi
967 chi
968 psi
969 omega
977 vartheta
981 phi
982 varpi
1008 varkappa
1009 varrho
"""

    private val byChar: Map<Char, Sym> by lazy {
        buildMap {
            for (line in CHARS_RAW.trim().lineSequence()) {
                if (line.isBlank()) continue
                val parts = line.split(' ')
                if (parts.size != 2) continue
                val sym = table[parts[1]] ?: continue
                put(parts[0].toInt().toChar(), sym)
            }
        }
    }

    /** 普通字符（`<` `,` `(` …）按官方映射取字形；没有映射时返回 null。 */
    fun forChar(c: Char): Sym? = byChar[c]
}
