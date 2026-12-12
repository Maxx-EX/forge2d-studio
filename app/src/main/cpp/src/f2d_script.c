/* ============================================================
 * Forge2D :: f2d_script.c
 * ForgeScript: lexer -> AST -> tree walking evaluator.
 * No bytecode, no GC, no dependency: nodes are arena allocated and the
 * whole program dies with the arena.
 * ============================================================ */
#include "f2d_script.h"

#include <math.h>
#include <stdio.h>
#include <string.h>

#include "f2d_core.h"

/* ----- engine services used by the natives (defined in f2d_engine.c) ----- */
extern float f2d_engine_input_axis(int idx);
extern bool f2d_engine_input_action(const char* name);
extern void f2d_engine_restart(void);
extern void f2d_engine_goto_scene(const char* name);
extern int  f2d_engine_sound_by_name(const char* name);
extern void f2d_engine_play_sound(int id, float vol, bool loop);
extern float f2d_engine_time(void);
extern void f2d_engine_shake(float amp, float dur);
extern void f2d_engine_set_time_scale(float v);
extern float f2d_engine_time_scale(void);
extern void f2d_engine_set_camera_bounds(float x, float y, float w, float h);
extern void f2d_engine_clear_camera_bounds(void);
extern void f2d_engine_fade(float dur);
extern float f2d_engine_cam_x(void);
extern float f2d_engine_cam_y(void);
extern void f2d_engine_set_label(int node, const char* text);
extern void f2d_engine_log_line(const char* text);

/* ============================================================
 * lexer
 * ============================================================ */
enum {
    OP_PLUS = 1, OP_MINUS, OP_STAR, OP_SLASH, OP_PERCENT,
    OP_EQEQ, OP_NE, OP_LT, OP_LE, OP_GT, OP_GE,
    OP_AND, OP_OR, OP_NOT, OP_ASSIGN,
    OP_LP, OP_RP, OP_LB, OP_RB, OP_LBRACE, OP_RBRACE,
    OP_COMMA, OP_DOT, OP_SEMI
};

enum { TK_EOF = 0, TK_NUM, TK_STR, TK_ID, TK_OP };

typedef struct {
    int kind;
    double num;
    char str[96];
    int op;
} Token;

#define MAX_TOKENS 4096

static void lex(const char* src, Token* toks, int* out_count, char* err, int err_len) {
    int n = 0;
    const char* p = src;
    while (*p && n < MAX_TOKENS - 1) {
        if (*p == ' ' || *p == '\t' || *p == '\r' || *p == '\n') { p++; continue; }
        if (*p == '#' || (*p == '/' && p[1] == '/')) {
            while (*p && *p != '\n') p++;
            continue;
        }
        Token* t = &toks[n];
        memset(t, 0, sizeof(Token));
        if ((*p >= '0' && *p <= '9') || (*p == '.' && p[1] >= '0' && p[1] <= '9')) {
            char buf[48];
            int k = 0;
            while (((*p >= '0' && *p <= '9') || *p == '.') && k < 47) buf[k++] = *p++;
            buf[k] = '\0';
            t->kind = TK_NUM;
            t->num = atof(buf);
            n++;
            continue;
        }
        if (*p == '"') {
            p++;
            int k = 0;
            while (*p && *p != '"' && k < 94) {
                if (*p == '\\' && p[1]) {
                    p++;
                    if (*p == 'n') t->str[k++] = '\n';
                    else t->str[k++] = *p;
                    p++;
                } else {
                    t->str[k++] = *p++;
                }
            }
            t->str[k] = '\0';
            if (*p == '"') p++;
            t->kind = TK_STR;
            n++;
            continue;
        }
        if ((*p >= 'a' && *p <= 'z') || (*p >= 'A' && *p <= 'Z') || *p == '_') {
            int k = 0;
            while (((*p >= 'a' && *p <= 'z') || (*p >= 'A' && *p <= 'Z') ||
                    (*p >= '0' && *p <= '9') || *p == '_') && k < 94) {
                t->str[k++] = *p++;
            }
            t->str[k] = '\0';
            t->kind = TK_ID;
            n++;
            continue;
        }
        t->kind = TK_OP;
        switch (*p) {
            case '+': t->op = OP_PLUS; p++; break;
            case '-': t->op = OP_MINUS; p++; break;
            case '*': t->op = OP_STAR; p++; break;
            case '/': t->op = OP_SLASH; p++; break;
            case '%': t->op = OP_PERCENT; p++; break;
            case '(': t->op = OP_LP; p++; break;
            case ')': t->op = OP_RP; p++; break;
            case '[': t->op = OP_LB; p++; break;
            case ']': t->op = OP_RB; p++; break;
            case '{': t->op = OP_LBRACE; p++; break;
            case '}': t->op = OP_RBRACE; p++; break;
            case ',': t->op = OP_COMMA; p++; break;
            case '.': t->op = OP_DOT; p++; break;
            case ';': t->op = OP_SEMI; p++; break;
            case '=':
                if (p[1] == '=') { t->op = OP_EQEQ; p += 2; }
                else { t->op = OP_ASSIGN; p++; }
                break;
            case '!':
                if (p[1] == '=') { t->op = OP_NE; p += 2; }
                else { t->op = OP_NOT; p++; }
                break;
            case '<':
                if (p[1] == '=') { t->op = OP_LE; p += 2; }
                else { t->op = OP_LT; p++; }
                break;
            case '>':
                if (p[1] == '=') { t->op = OP_GE; p += 2; }
                else { t->op = OP_GT; p++; }
                break;
            case '&':
                if (p[1] == '&') { t->op = OP_AND; p += 2; }
                else { t->op = OP_AND; p++; }
                break;
            case '|':
                if (p[1] == '|') { t->op = OP_OR; p += 2; }
                else { t->op = OP_OR; p++; }
                break;
            default:
                snprintf(err, (size_t)err_len, "unexpected char '%c'", *p);
                p++;
                break;
        }
        n++;
    }
    toks[n].kind = TK_EOF;
    toks[n].op = 0;
    toks[n].str[0] = '\0';
    *out_count = n + 1;
}

/* ============================================================
 * AST
 * ============================================================ */
enum {
    A_NUM = 0, A_STR, A_IDENT, A_BIN, A_UN, A_ASSIGN, A_CALL, A_MEMBER,
    A_INDEX, A_IF, A_WHILE, A_BLOCK, A_RETURN, A_BREAK, A_CONT, A_EXPR
};

typedef struct Ast {
    int kind;
    int op;
    double num;
    char str[96];
    struct Ast* k[3];
    struct Ast* next;
} Ast;

typedef struct {
    Token* toks;
    int count;
    int pos;
    Arena* arena;
    char err[160];
    bool failed;
} Parser;

static Ast* ast_new(Parser* ps, int kind) {
    Ast* a = (Ast*)arena_alloc(ps->arena, sizeof(Ast));
    if (!a) { ps->failed = true; return NULL; }
    memset(a, 0, sizeof(Ast));
    a->kind = kind;
    return a;
}

static Token* peek(Parser* ps) { return &ps->toks[ps->pos]; }
static Token* adv(Parser* ps) {
    Token* t = &ps->toks[ps->pos];
    if (ps->pos < ps->count - 1) ps->pos++;
    return t;
}

static bool is_op(Parser* ps, int op) {
    Token* t = peek(ps);
    return t->kind == TK_OP && t->op == op;
}
static bool is_kw(Parser* ps, const char* kw) {
    Token* t = peek(ps);
    return t->kind == TK_ID && strcmp(t->str, kw) == 0;
}
static bool eat_op(Parser* ps, int op) {
    if (is_op(ps, op)) { adv(ps); return true; }
    return false;
}
static bool eat_kw(Parser* ps, const char* kw) {
    if (is_kw(ps, kw)) { adv(ps); return true; }
    return false;
}
static void perr(Parser* ps, const char* msg) {
    if (!ps->failed) {
        snprintf(ps->err, sizeof(ps->err), "%s", msg);
    }
    ps->failed = true;
}

static Ast* parse_expr(Parser* ps);
static Ast* parse_stmt(Parser* ps);

static Ast* parse_primary(Parser* ps) {
    Token* t = peek(ps);
    if (t->kind == TK_NUM) {
        adv(ps);
        Ast* a = ast_new(ps, A_NUM);
        if (a) a->num = t->num;
        return a;
    }
    if (t->kind == TK_STR) {
        adv(ps);
        Ast* a = ast_new(ps, A_STR);
        if (a) snprintf(a->str, sizeof(a->str), "%s", t->str);
        return a;
    }
    if (t->kind == TK_ID) {
        if (strcmp(t->str, "true") == 0) {
            adv(ps);
            Ast* a = ast_new(ps, A_NUM);
            if (a) a->num = 1;
            return a;
        }
        if (strcmp(t->str, "false") == 0) {
            adv(ps);
            Ast* a = ast_new(ps, A_NUM);
            if (a) a->num = 0;
            return a;
        }
        if (strcmp(t->str, "not") == 0) {
            adv(ps);
            Ast* a = ast_new(ps, A_UN);
            if (a) {
                a->op = OP_NOT;
                a->k[0] = parse_expr(ps);
            }
            return a;
        }
        adv(ps);
        Ast* id = ast_new(ps, A_IDENT);
        if (!id) return NULL;
        snprintf(id->str, sizeof(id->str), "%s", t->str);
        /* postfix chain: .member, [index], (args) */
        for (;;) {
            if (is_op(ps, OP_LP)) {
                adv(ps);
                Ast* call = ast_new(ps, A_CALL);
                if (!call) return NULL;
                call->k[0] = id;
                Ast* arghead = NULL;
                Ast* argtail = NULL;
                if (!is_op(ps, OP_RP)) {
                    for (;;) {
                        Ast* arg = parse_expr(ps);
                        if (!arg) return id;
                        if (!arghead) arghead = argtail = arg;
                        else { argtail->next = arg; argtail = arg; }
                        if (eat_op(ps, OP_COMMA)) continue;
                        break;
                    }
                }
                eat_op(ps, OP_RP);
                call->k[1] = arghead;
                id = call;
            } else if (is_op(ps, OP_DOT)) {
                adv(ps);
                Token* name = adv(ps);
                Ast* mem = ast_new(ps, A_MEMBER);
                if (!mem) return NULL;
                mem->k[0] = id;
                snprintf(mem->str, sizeof(mem->str), "%s", name->str);
                id = mem;
            } else if (is_op(ps, OP_LB)) {
                adv(ps);
                Ast* idx = ast_new(ps, A_INDEX);
                if (!idx) return NULL;
                idx->k[0] = id;
                idx->k[1] = parse_expr(ps);
                eat_op(ps, OP_RB);
                id = idx;
            } else {
                break;
            }
        }
        return id;
    }
    if (is_op(ps, OP_LP)) {
        adv(ps);
        Ast* e = parse_expr(ps);
        eat_op(ps, OP_RP);
        return e;
    }
    perr(ps, "expected expression");
    return ast_new(ps, A_NUM);
}

static Ast* mk_bin(Parser* ps, int op, Ast* l, Ast* r) {
    Ast* a = ast_new(ps, A_BIN);
    if (!a) return l;
    a->op = op;
    a->k[0] = l;
    a->k[1] = r;
    return a;
}

static Ast* parse_unary(Parser* ps) {
    if (is_op(ps, OP_MINUS)) {
        adv(ps);
        Ast* a = ast_new(ps, A_UN);
        if (a) { a->op = OP_MINUS; a->k[0] = parse_unary(ps); }
        return a;
    }
    if (is_op(ps, OP_NOT)) {
        adv(ps);
        Ast* a = ast_new(ps, A_UN);
        if (a) { a->op = OP_NOT; a->k[0] = parse_unary(ps); }
        return a;
    }
    return parse_primary(ps);
}

static Ast* parse_mul(Parser* ps) {
    Ast* l = parse_unary(ps);
    for (;;) {
        if (is_op(ps, OP_STAR)) { adv(ps); l = mk_bin(ps, OP_STAR, l, parse_unary(ps)); }
        else if (is_op(ps, OP_SLASH)) { adv(ps); l = mk_bin(ps, OP_SLASH, l, parse_unary(ps)); }
        else if (is_op(ps, OP_PERCENT)) { adv(ps); l = mk_bin(ps, OP_PERCENT, l, parse_unary(ps)); }
        else break;
    }
    return l;
}

static Ast* parse_add(Parser* ps) {
    Ast* l = parse_mul(ps);
    for (;;) {
        if (is_op(ps, OP_PLUS)) { adv(ps); l = mk_bin(ps, OP_PLUS, l, parse_mul(ps)); }
        else if (is_op(ps, OP_MINUS)) { adv(ps); l = mk_bin(ps, OP_MINUS, l, parse_mul(ps)); }
        else break;
    }
    return l;
}

static Ast* parse_cmp(Parser* ps) {
    Ast* l = parse_add(ps);
    for (;;) {
        int op = 0;
        if (is_op(ps, OP_LT)) op = OP_LT;
        else if (is_op(ps, OP_LE)) op = OP_LE;
        else if (is_op(ps, OP_GT)) op = OP_GT;
        else if (is_op(ps, OP_GE)) op = OP_GE;
        if (!op) break;
        adv(ps);
        l = mk_bin(ps, op, l, parse_add(ps));
    }
    return l;
}

static Ast* parse_eq(Parser* ps) {
    Ast* l = parse_cmp(ps);
    for (;;) {
        int op = 0;
        if (is_op(ps, OP_EQEQ)) op = OP_EQEQ;
        else if (is_op(ps, OP_NE)) op = OP_NE;
        if (!op) break;
        adv(ps);
        l = mk_bin(ps, op, l, parse_cmp(ps));
    }
    return l;
}

static Ast* parse_and(Parser* ps) {
    Ast* l = parse_eq(ps);
    while (is_op(ps, OP_AND) || is_kw(ps, "and")) {
        adv(ps);
        l = mk_bin(ps, OP_AND, l, parse_eq(ps));
    }
    return l;
}

static Ast* parse_expr(Parser* ps) {
    Ast* l = parse_and(ps);
    while (is_op(ps, OP_OR) || is_kw(ps, "or")) {
        adv(ps);
        l = mk_bin(ps, OP_OR, l, parse_and(ps));
    }
    return l;
}

static Ast* parse_block(Parser* ps) {
    Ast* blk = ast_new(ps, A_BLOCK);
    if (!blk) return NULL;
    if (!eat_op(ps, OP_LBRACE)) {
        perr(ps, "expected '{'");
        return blk;
    }
    Ast* head = NULL;
    Ast* tail = NULL;
    while (!is_op(ps, OP_RBRACE) && peek(ps)->kind != TK_EOF && !ps->failed) {
        Ast* s = parse_stmt(ps);
        if (!s) break;
        if (!head) head = tail = s;
        else { tail->next = s; tail = s; }
    }
    eat_op(ps, OP_RBRACE);
    blk->k[0] = head;
    return blk;
}

static Ast* parse_stmt(Parser* ps) {
    if (is_op(ps, OP_LBRACE)) return parse_block(ps);
    if (eat_kw(ps, "var") || eat_kw(ps, "let")) {
        Token* name = adv(ps);
        Ast* a = ast_new(ps, A_ASSIGN);
        if (!a) return NULL;
        Ast* id = ast_new(ps, A_IDENT);
        if (id) snprintf(id->str, sizeof(id->str), "%s", name->str);
        a->k[0] = id;
        if (eat_op(ps, OP_ASSIGN)) a->k[1] = parse_expr(ps);
        else { Ast* zero = ast_new(ps, A_NUM); a->k[1] = zero; }
        return a;
    }
    if (eat_kw(ps, "if")) {
        Ast* a = ast_new(ps, A_IF);
        if (!a) return NULL;
        eat_op(ps, OP_LP);
        a->k[0] = parse_expr(ps);
        eat_op(ps, OP_RP);
        a->k[1] = parse_stmt(ps);
        if (eat_kw(ps, "else")) a->k[2] = parse_stmt(ps);
        return a;
    }
    if (eat_kw(ps, "while")) {
        Ast* a = ast_new(ps, A_WHILE);
        if (!a) return NULL;
        eat_op(ps, OP_LP);
        a->k[0] = parse_expr(ps);
        eat_op(ps, OP_RP);
        a->k[1] = parse_stmt(ps);
        return a;
    }
    if (eat_kw(ps, "return")) {
        Ast* a = ast_new(ps, A_RETURN);
        if (!a) return NULL;
        if (!is_op(ps, OP_RBRACE) && peek(ps)->kind != TK_EOF) a->k[0] = parse_expr(ps);
        return a;
    }
    if (eat_kw(ps, "break")) return ast_new(ps, A_BREAK);
    if (eat_kw(ps, "continue")) return ast_new(ps, A_CONT);

    Ast* e = parse_expr(ps);
    if (is_op(ps, OP_ASSIGN)) {
        adv(ps);
        Ast* a = ast_new(ps, A_ASSIGN);
        if (!a) return e;
        a->k[0] = e;
        a->k[1] = parse_expr(ps);
        return a;
    }
    Ast* s = ast_new(ps, A_EXPR);
    if (s) s->k[0] = e;
    return s;
}

/* ============================================================
 * program storage
 * ============================================================ */
typedef struct {
    bool used;
    char name[40];
    char* source;
    Arena arena;
    Ast* body;              /* top level statements */
    Ast* on_start;
    Ast* on_update;
    Ast* on_collide;
    Ast* on_touch;
    char param_update[24];
    char param_collide[24];
    char param_touch_x[24];
    char param_touch_y[24];
    char error[160];
    int node_count;
} Program;

static Program g_programs[F2D_MAX_PROGRAMS];
static int g_program_count = 0;

/* ============================================================
 * values
 * ============================================================ */
enum { VT_NUM = 0, VT_STR = 1, VT_NIL = 2 };

typedef struct {
    int type;
    double num;
    char str[96];
} Value;

typedef struct Var {
    char name[32];
    Value v;
} Var;

typedef struct {
    bool used;
    int node;
    int prog;
    Var vars[48];
    int var_count;
    bool started;
} Instance;

static Instance g_inst[F2D_MAX_INSTANCES];
static float g_time = 0;

static Value vnum(double n) { Value v; v.type = VT_NUM; v.num = n; v.str[0] = '\0'; return v; }
static Value vstr(const char* s) {
    Value v;
    v.type = VT_STR;
    v.num = 0;
    snprintf(v.str, sizeof(v.str), "%s", s ? s : "");
    return v;
}

static double to_num(Value v) {
    if (v.type == VT_NUM) return v.num;
    if (v.type == VT_STR) return atof(v.str);
    return 0;
}

static bool truthy(Value v) {
    if (v.type == VT_NUM) return v.num != 0.0;
    if (v.type == VT_STR) return v.str[0] != '\0';
    return false;
}

/* forward */
static Value eval(Parser* ps, Ast* a, Scene* s, Instance* in, float dt, int* ctl);
static Value call_native(Scene* s, Instance* in, const char* name, Value* args, int argc, float dt);

static Var* var_find(Instance* in, const char* name) {
    for (int i = 0; i < in->var_count; i++) {
        if (strcmp(in->vars[i].name, name) == 0) return &in->vars[i];
    }
    return NULL;
}

static Var* var_ensure(Instance* in, const char* name) {
    Var* v = var_find(in, name);
    if (v) return v;
    if (in->var_count >= 48) return NULL;
    v = &in->vars[in->var_count++];
    snprintf(v->name, sizeof(v->name), "%s", name);
    v->v = vnum(0);
    return v;
}

/* dynamic engine provided values */
static bool builtin_var(Scene* s, Instance* in, const char* name, float dt, Value* out) {
    Node* n = (in && in->node >= 0 && s->nodes[in->node].alive) ? &s->nodes[in->node] : NULL;
    if (strcmp(name, "dt") == 0) { *out = vnum(dt); return true; }
    if (strcmp(name, "time") == 0) { *out = vnum(f2d_engine_time()); return true; }
    if (strcmp(name, "ix") == 0) { *out = vnum(f2d_engine_input_axis(0)); return true; }
    if (strcmp(name, "iy") == 0) { *out = vnum(f2d_engine_input_axis(1)); return true; }
    if (strcmp(name, "cam_x") == 0) { *out = vnum(f2d_engine_cam_x()); return true; }
    if (strcmp(name, "cam_y") == 0) { *out = vnum(f2d_engine_cam_y()); return true; }
    if (strcmp(name, "time_scale") == 0) { *out = vnum(f2d_engine_time_scale()); return true; }
    if (!n) return false;
    if (strcmp(name, "x") == 0) { *out = vnum(n->pos.x); return true; }
    if (strcmp(name, "y") == 0) { *out = vnum(n->pos.y); return true; }
    if (strcmp(name, "vx") == 0) { *out = vnum(n->body.vel.x); return true; }
    if (strcmp(name, "vy") == 0) { *out = vnum(n->body.vel.y); return true; }
    if (strcmp(name, "grounded") == 0) { *out = vnum(n->body.grounded ? 1 : 0); return true; }
    if (strcmp(name, "self") == 0) { *out = vstr(n->name); return true; }
    if (strcmp(name, "rot") == 0) { *out = vnum(n->rot); return true; }
    return false;
}

static Value eval(Parser* ps, Ast* a, Scene* s, Instance* in, float dt, int* ctl) {
    (void)ps;
    if (!a) return vnum(0);
    switch (a->kind) {
        case A_NUM: return vnum(a->num);
        case A_STR: return vstr(a->str);
        case A_IDENT: {
            Var* v = in ? var_find(in, a->str) : NULL;
            if (v) return v->v;
            Value bv;
            if (builtin_var(s, in, a->str, dt, &bv)) return bv;
            return vnum(0);
        }
        case A_UN: {
            Value v = eval(ps, a->k[0], s, in, dt, ctl);
            if (a->op == OP_NOT) return vnum(truthy(v) ? 0 : 1);
            return vnum(-to_num(v));
        }
        case A_BIN: {
            Value l = eval(ps, a->k[0], s, in, dt, ctl);
            if (a->op == OP_AND) {
                if (!truthy(l)) return vnum(0);
                Value r = eval(ps, a->k[1], s, in, dt, ctl);
                return vnum(truthy(r) ? 1 : 0);
            }
            if (a->op == OP_OR) {
                if (truthy(l)) return vnum(1);
                Value r = eval(ps, a->k[1], s, in, dt, ctl);
                return vnum(truthy(r) ? 1 : 0);
            }
            Value r = eval(ps, a->k[1], s, in, dt, ctl);
            if (a->op == OP_PLUS && (l.type == VT_STR || r.type == VT_STR)) {
                char buf[96];
                if (l.type == VT_STR) snprintf(buf, sizeof(buf), "%s%s", l.str, r.type == VT_STR ? r.str : "");
                else {
                    char nb[32];
                    snprintf(nb, sizeof(nb), "%g", l.num);
                    snprintf(buf, sizeof(buf), "%s%s", nb, r.type == VT_STR ? r.str : "");
                }
                return vstr(buf);
            }
            double x = to_num(l), y = to_num(r);
            switch (a->op) {
                case OP_PLUS: return vnum(x + y);
                case OP_MINUS: return vnum(x - y);
                case OP_STAR: return vnum(x * y);
                case OP_SLASH: return vnum(y == 0 ? 0 : x / y);
                case OP_PERCENT: return vnum(y == 0 ? 0 : fmod(x, y));
                case OP_EQEQ: return vnum((l.type == VT_STR && r.type == VT_STR) ? (strcmp(l.str, r.str) == 0) : (x == y));
                case OP_NE: return vnum((l.type == VT_STR && r.type == VT_STR) ? (strcmp(l.str, r.str) != 0) : (x != y));
                case OP_LT: return vnum(x < y);
                case OP_LE: return vnum(x <= y);
                case OP_GT: return vnum(x > y);
                case OP_GE: return vnum(x >= y);
                default: return vnum(0);
            }
        }
        case A_ASSIGN: {
            Value v = eval(ps, a->k[1], s, in, dt, ctl);
            if (a->k[0] && a->k[0]->kind == A_IDENT && in) {
                Var* var = var_ensure(in, a->k[0]->str);
                if (var) var->v = v;
            } else if (a->k[0] && a->k[0]->kind == A_MEMBER && !in) {
                /* noop */
            }
            return v;
        }
        case A_CALL: {
            const char* fname = (a->k[0] && a->k[0]->kind == A_IDENT) ? a->k[0]->str : "";
            Value args[8];
            int argc = 0;
            Ast* arg = a->k[1];
            while (arg && argc < 8) {
                args[argc++] = eval(ps, arg, s, in, dt, ctl);
                arg = arg->next;
            }
            if (fname[0] == '\0' && a->k[0] && a->k[0]->kind == A_MEMBER) {
                /* obj.method(args) — map to method name */
                fname = a->k[0]->str;
            }
            return call_native(s, in, fname, args, argc, dt);
        }
        case A_MEMBER: {
            /* scene.time style read: fall back to builtin */
            if (a->k[0] && a->k[0]->kind == A_IDENT) {
                Value bv;
                if (builtin_var(s, in, a->str, dt, &bv)) return bv;
            }
            return vnum(0);
        }
        case A_INDEX:
        case A_EXPR:
            return eval(ps, a->kind == A_INDEX ? a->k[0] : a->k[0], s, in, dt, ctl);
        default:
            return vnum(0);
    }
}

/* ============================================================
 * natives
 * ============================================================ */
static void burst_at(Scene* s, int node) { f2d_emitter_burst(s, node, 14); }

static Value call_native(Scene* s, Instance* in, const char* name, Value* args, int argc, float dt) {
    (void)dt;
    Node* n = (in && in->node >= 0 && s->nodes[in->node].alive) ? &s->nodes[in->node] : NULL;
    double a0 = argc > 0 ? to_num(args[0]) : 0;
    double a1 = argc > 1 ? to_num(args[1]) : 0;
    double a2 = argc > 2 ? to_num(args[2]) : 0;
    double a3 = argc > 3 ? to_num(args[3]) : 1;

    if (strcmp(name, "move") == 0) {
        if (n) { n->pos.x += (float)a0; n->pos.y += (float)a1; }
        return vnum(0);
    }
    if (strcmp(name, "setpos") == 0) {
        if (n) { n->pos.x = (float)a0; n->pos.y = (float)a1; }
        return vnum(0);
    }
    if (strcmp(name, "getx") == 0) return vnum(n ? n->pos.x : 0);
    if (strcmp(name, "gety") == 0) return vnum(n ? n->pos.y : 0);
    if (strcmp(name, "push") == 0) {
        if (n) { n->body.vel.x = (float)a0; n->body.vel.y = (float)a1; }
        return vnum(0);
    }
    if (strcmp(name, "impulse") == 0) {
        if (n) { n->body.vel.x += (float)a0; n->body.vel.y += (float)a1; }
        return vnum(0);
    }
    if (strcmp(name, "getvx") == 0) return vnum(n ? n->body.vel.x : 0);
    if (strcmp(name, "getvy") == 0) return vnum(n ? n->body.vel.y : 0);
    if (strcmp(name, "grounded") == 0) return vnum(n && n->body.grounded ? 1 : 0);
    if (strcmp(name, "scale") == 0) {
        if (n) { n->scale.x = (float)a0; n->scale.y = argc > 1 ? (float)a1 : (float)a0; }
        return vnum(0);
    }
    if (strcmp(name, "rotate") == 0) {
        if (n) n->rot = (float)(a0 * F2D_PI / 180.0);
        return vnum(0);
    }
    if (strcmp(name, "tint") == 0) {
        if (n) n->tint = rgba((float)a0, (float)a1, (float)a2, (float)(argc > 3 ? a3 : 1.0));
        return vnum(0);
    }
    if (strcmp(name, "alpha") == 0) {
        if (n) n->tint.a = (float)a0;
        return vnum(0);
    }
    if (strcmp(name, "visible") == 0) {
        if (n) n->visible = a0 != 0;
        return vnum(0);
    }
    if (strcmp(name, "hide") == 0) { if (n) n->visible = false; return vnum(0); }
    if (strcmp(name, "show") == 0) { if (n) n->visible = true; return vnum(0); }
    if (strcmp(name, "emit") == 0) {
        if (n) f2d_emitter_burst(s, in->node, argc > 0 ? (int)a0 : 14);
        return vnum(0);
    }
    if (strcmp(name, "time_scale") == 0) {
        f2d_engine_set_time_scale(argc > 0 ? (float)a0 : 1.0f);
        return vnum(0);
    }
    if (strcmp(name, "cam_bounds") == 0) {
        f2d_engine_set_camera_bounds((float)a0, (float)a1, (float)a2, (float)a3);
        return vnum(0);
    }
    if (strcmp(name, "cam_free") == 0) {
        f2d_engine_clear_camera_bounds();
        return vnum(0);
    }
    if (strcmp(name, "fade") == 0) {
        f2d_engine_fade(argc > 0 ? (float)a0 : 0.35f);
        return vnum(0);
    }
    if (strcmp(name, "shake") == 0) {
        f2d_engine_shake(argc > 0 ? (float)a0 : 6.0f, argc > 1 ? (float)a1 : 0.28f);
        return vnum(0);
    }
    if (strcmp(name, "lerp") == 0) {
        return vnum(a0 + (a1 - a0) * a2);
    }
    if (strcmp(name, "text") == 0) {
        if (n) {
            f2d_engine_set_label(in->node, argc > 0 ? (args[0].type == VT_STR ? args[0].str : "") : "");
        }
        return vnum(0);
    }
    if (strcmp(name, "spawn") == 0) {
        const char* tmpl = argc > 0 ? args[0].str : "";
        int src = f2d_node_find(s, tmpl);
        if (src >= 0) {
            Node* sn = &s->nodes[src];
            int idx = f2d_node_add(s, sn->name, (float)a1, (float)a2);
            if (idx >= 0) {
                Node* dn = &s->nodes[idx];
                int keep_children = sn->first_child;
                *dn = *sn;
                dn->alive = true;
                dn->parent = -1;
                dn->first_child = -1;
                dn->next_sibling = -1;
                dn->script = -1;
                dn->pos = v2((float)a1, (float)a2);
                dn->tm.data = NULL;
                dn->tm.cap = 0;
                dn->tm.cols = sn->tm.cols;
                dn->tm.rows = sn->tm.rows;
                if (sn->tm.cols > 0) {
                    f2d_tilemap_resize(&dn->tm, sn->tm.cols, sn->tm.rows);
                    for (int k = 0; k < sn->tm.cols * sn->tm.rows; k++) dn->tm.data[k] = sn->tm.data[k];
                }
                (void)keep_children;
                return vnum(idx);
            }
        }
        f2d_log(F2D_LOG_WARN, "script: spawn('%s') template not found", tmpl);
        return vnum(-1);
    }
    if (strcmp(name, "destroy") == 0) {
        if (argc > 0 && args[0].type == VT_STR && args[0].str[0]) {
            int target = f2d_node_find(s, args[0].str);
            if (target >= 0) f2d_node_remove(s, target);
        } else if (n) {
            int self = in->node;
            f2d_node_remove(s, self);
        }
        return vnum(0);
    }
    if (strcmp(name, "log") == 0) {
        char buf[128];
        if (argc > 0) {
            if (args[0].type == VT_STR) snprintf(buf, sizeof(buf), "%s", args[0].str);
            else snprintf(buf, sizeof(buf), "%g", args[0].num);
        } else buf[0] = '\0';
        f2d_log(F2D_LOG_INFO, "[script] %s", buf);
        return vnum(0);
    }
    if (strcmp(name, "rand") == 0) {
        double lo = argc > 0 ? a0 : 0;
        double hi = argc > 1 ? a1 : 1;
        double t = (double)(rand() % 10000) / 10000.0;
        return vnum(lo + t * (hi - lo));
    }
    if (strcmp(name, "abs") == 0) return vnum(fabs(a0));
    if (strcmp(name, "sin") == 0) return vnum(sin(a0));
    if (strcmp(name, "cos") == 0) return vnum(cos(a0));
    if (strcmp(name, "floor") == 0) return vnum(floor(a0));
    if (strcmp(name, "ceil") == 0) return vnum(ceil(a0));
    if (strcmp(name, "round") == 0) return vnum(round(a0));
    if (strcmp(name, "sqrt") == 0) return vnum(a0 > 0 ? sqrt(a0) : 0);
    if (strcmp(name, "sign") == 0) return vnum(a0 > 0 ? 1 : (a0 < 0 ? -1 : 0));
    if (strcmp(name, "min") == 0) return vnum(a0 < a1 ? a0 : a1);
    if (strcmp(name, "max") == 0) return vnum(a0 > a1 ? a0 : a1);
    if (strcmp(name, "clamp") == 0) return vnum(a0 < a1 ? a1 : (a0 > a2 ? a2 : a0));
    if (strcmp(name, "dist") == 0) {
        double dx = a2 - a0, dy = a3 - a1;
        return vnum(sqrt(dx * dx + dy * dy));
    }
    if (strcmp(name, "dist_to") == 0) {
        const char* other = argc > 0 ? args[0].str : "";
        int t = f2d_node_find(s, other);
        if (t < 0 || !n) return vnum(9999);
        float dx = s->nodes[t].pos.x - n->pos.x;
        float dy = s->nodes[t].pos.y - n->pos.y;
        return vnum(sqrt(dx * dx + dy * dy));
    }
    if (strcmp(name, "find_x") == 0) {
        int t = f2d_node_find(s, args[0].str);
        return vnum(t >= 0 ? s->nodes[t].pos.x : 0);
    }
    if (strcmp(name, "find_y") == 0) {
        int t = f2d_node_find(s, args[0].str);
        return vnum(t >= 0 ? s->nodes[t].pos.y : 0);
    }
    if (strcmp(name, "find_tag_x") == 0) {
        int t = f2d_node_find_tag(s, args[0].str, -1);
        return vnum(t >= 0 ? s->nodes[t].pos.x : 0);
    }
    if (strcmp(name, "find_tag_y") == 0) {
        int t = f2d_node_find_tag(s, args[0].str, -1);
        return vnum(t >= 0 ? s->nodes[t].pos.y : 0);
    }
    if (strcmp(name, "tag_count") == 0 || strcmp(name, "count") == 0) {
        int c = 0, idx = -1;
        while ((idx = f2d_node_find_tag(s, args[0].str, idx)) >= 0) c++;
        return vnum(c);
    }
    if (strcmp(name, "action") == 0 || strcmp(name, "pressed") == 0) {
        return vnum(f2d_engine_input_action(argc > 0 ? args[0].str : "") ? 1 : 0);
    }
    if (strcmp(name, "axis") == 0) return vnum(f2d_engine_input_axis(argc > 0 ? (int)a0 : 0));
    if (strcmp(name, "play") == 0) {
        int id = f2d_engine_sound_by_name(argc > 0 ? args[0].str : "");
        if (id >= 0) f2d_engine_play_sound(id, argc > 1 ? (float)a1 : 1.0f, false);
        return vnum(id);
    }
    if (strcmp(name, "loop_sound") == 0) {
        int id = f2d_engine_sound_by_name(argc > 0 ? args[0].str : "");
        if (id >= 0) f2d_engine_play_sound(id, argc > 1 ? (float)a1 : 1.0f, true);
        return vnum(id);
    }
    if (strcmp(name, "restart") == 0) { f2d_engine_restart(); return vnum(0); }
    if (strcmp(name, "goto_scene") == 0) {
        f2d_engine_goto_scene(argc > 0 ? args[0].str : "");
        return vnum(0);
    }
    if (strcmp(name, "time") == 0) return vnum(f2d_engine_time());
    if (strcmp(name, "burst") == 0) {
        if (n) burst_at(s, in->node);
        return vnum(0);
    }
    if (strcmp(name, "overlap") == 0 || strcmp(name, "hits") == 0) {
        if (!n) return vnum(0);
        const char* other = argc > 0 ? args[0].str : "";
        int t = f2d_node_find(s, other);
        if (t < 0) return vnum(0);
        Rect A = f2d_node_world_rect(s, in->node);
        Rect B = f2d_node_world_rect(s, t);
        return vnum(rect_overlap(A, B) ? 1 : 0);
    }
    f2d_log(F2D_LOG_WARN, "script: unknown function '%s'", name);
    return vnum(0);
}

/* ============================================================
 * execution
 * ============================================================ */
static void exec_block(Parser* ps, Ast* node, Scene* s, Instance* in, float dt, int* ctl) {
    Ast* st = node;
    int guard = 0;
    while (st && guard++ < 10000) {
        if (*ctl != 0) return;
        switch (st->kind) {
            case A_ASSIGN:
                eval(ps, st, s, in, dt, ctl);
                break;
            case A_EXPR:
                eval(ps, st->k[0], s, in, dt, ctl);
                break;
            case A_IF: {
                Value c = eval(ps, st->k[0], s, in, dt, ctl);
                if (truthy(c)) {
                    if (st->k[1]) exec_block(ps, st->k[1], s, in, dt, ctl);
                } else if (st->k[2]) {
                    exec_block(ps, st->k[2], s, in, dt, ctl);
                }
                break;
            }
            case A_WHILE: {
                int spins = 0;
                while (spins++ < 20000) {
                    Value c = eval(ps, st->k[0], s, in, dt, ctl);
                    if (!truthy(c)) break;
                    if (st->k[1]) exec_block(ps, st->k[1], s, in, dt, ctl);
                    if (*ctl == 1) { *ctl = 0; break; }
                    if (*ctl == 3) return;
                }
                break;
            }
            case A_BLOCK:
                exec_block(ps, st->k[0], s, in, dt, ctl);
                break;
            case A_RETURN:
                *ctl = 3;
                return;
            case A_BREAK:
                *ctl = 1;
                return;
            case A_CONT:
                *ctl = 2;
                return;
            default:
                eval(ps, st, s, in, dt, ctl);
                break;
        }
        st = st->next;
    }
}

/* ============================================================
 * public API
 * ============================================================ */
void f2d_script_init(void) {
    memset(g_programs, 0, sizeof(g_programs));
    memset(g_inst, 0, sizeof(g_inst));
    g_program_count = 0;
    g_time = 0;
}

void f2d_script_shutdown(void) {
    for (int i = 0; i < F2D_MAX_PROGRAMS; i++) {
        if (g_programs[i].source) free(g_programs[i].source);
        g_programs[i].source = NULL;
        if (g_programs[i].used) arena_destroy(&g_programs[i].arena);
        g_programs[i].used = false;
    }
    memset(g_inst, 0, sizeof(g_inst));
}

int f2d_script_find(const char* name) {
    if (!name) return -1;
    for (int i = 0; i < F2D_MAX_PROGRAMS; i++) {
        if (g_programs[i].used && strcmp(g_programs[i].name, name) == 0) return i;
    }
    return -1;
}

const char* f2d_script_name(int idx) {
    if (idx < 0 || idx >= F2D_MAX_PROGRAMS || !g_programs[idx].used) return "";
    return g_programs[idx].name;
}

const char* f2d_script_error(int idx) {
    if (idx < 0 || idx >= F2D_MAX_PROGRAMS) return "invalid program";
    return g_programs[idx].error;
}

int f2d_script_compile(const char* name, const char* source) {
    if (!name || !source) return -1;
    int slot = f2d_script_find(name);
    if (slot < 0) {
        for (int i = 0; i < F2D_MAX_PROGRAMS; i++) {
            if (!g_programs[i].used) { slot = i; break; }
        }
    }
    if (slot < 0) return -1;
    Program* p = &g_programs[slot];
    if (p->used) {
        arena_destroy(&p->arena);
        if (p->source) { free(p->source); p->source = NULL; }
    }
    memset(p, 0, sizeof(Program));
    p->used = true;
    snprintf(p->name, sizeof(p->name), "%s", name);
    p->source = f2d_strdup(source);

    Token* toks = (Token*)malloc(sizeof(Token) * MAX_TOKENS);
    if (!toks) return -1;
    int tcount = 0;
    Parser ps;
    memset(&ps, 0, sizeof(ps));
    lex(source, toks, &tcount, p->error, (int)sizeof(p->error));
    ps.toks = toks;
    ps.count = tcount;
    ps.pos = 0;
    arena_init(&p->arena, 16384);
    ps.arena = &p->arena;

    Ast* body_head = NULL;
    Ast* body_tail = NULL;
    while (peek(&ps)->kind != TK_EOF && !ps.failed) {
        if (is_kw(&ps, "on")) {
            adv(&ps);
            char evt[32] = {0};
            Token* ev = peek(&ps);
            if (ev->kind == TK_ID) {
                snprintf(evt, sizeof(evt), "%s", ev->str);
                adv(&ps);
            }
            char p1[24] = {0}, p2[24] = {0};
            if (eat_op(&ps, OP_LP)) {
                if (peek(&ps)->kind == TK_ID) {
                    snprintf(p1, sizeof(p1), "%s", peek(&ps)->str);
                    adv(&ps);
                }
                if (eat_op(&ps, OP_COMMA)) {
                    if (peek(&ps)->kind == TK_ID) {
                        snprintf(p2, sizeof(p2), "%s", peek(&ps)->str);
                        adv(&ps);
                    }
                }
                eat_op(&ps, OP_RP);
            }
            Ast* blk = parse_block(&ps);
            if (strcmp(evt, "start") == 0) { p->on_start = blk; }
            else if (strcmp(evt, "update") == 0) {
                p->on_update = blk;
                snprintf(p->param_update, sizeof(p->param_update), "%s", p1[0] ? p1 : "dt");
            } else if (strcmp(evt, "collide") == 0) {
                p->on_collide = blk;
                snprintf(p->param_collide, sizeof(p->param_collide), "%s", p1[0] ? p1 : "other");
            } else if (strcmp(evt, "touch") == 0) {
                p->on_touch = blk;
                snprintf(p->param_touch_x, sizeof(p->param_touch_x), "%s", p1[0] ? p1 : "tx");
                snprintf(p->param_touch_y, sizeof(p->param_touch_y), "%s", p2[0] ? p2 : "ty");
            } else {
                f2d_log(F2D_LOG_WARN, "script '%s': unknown event '%s'", name, evt);
            }
        } else {
            Ast* st = parse_stmt(&ps);
            if (!st) break;
            if (!body_head) body_head = body_tail = st;
            else { body_tail->next = st; body_tail = st; }
        }
    }
    p->body = body_head;
    if (ps.failed) {
        snprintf(p->error, sizeof(p->error), "%s", ps.err[0] ? ps.err : "parse error");
        f2d_log(F2D_LOG_ERROR, "script '%s' failed to compile: %s", name, p->error);
        arena_destroy(&p->arena);
        free(toks);
        p->used = false;
        return -1;
    }
    free(toks);
    f2d_log(F2D_LOG_INFO, "script '%s' compiled (%d bytes)", name, (int)strlen(source));
    return slot;
}

int f2d_script_attach(Scene* s, int node, const char* name) {
    (void)s;
    int prog = f2d_script_find(name);
    if (prog < 0) return -1;
    /* reuse instance bound to the same node */
    for (int i = 0; i < F2D_MAX_INSTANCES; i++) {
        if (g_inst[i].used && g_inst[i].node == node) {
            g_inst[i].prog = prog;
            g_inst[i].started = false;
            g_inst[i].var_count = 0;
            return i;
        }
    }
    for (int i = 0; i < F2D_MAX_INSTANCES; i++) {
        if (!g_inst[i].used) {
            memset(&g_inst[i], 0, sizeof(Instance));
            g_inst[i].used = true;
            g_inst[i].node = node;
            g_inst[i].prog = prog;
            return i;
        }
    }
    return -1;
}

void f2d_script_detach_node(int node) {
    for (int i = 0; i < F2D_MAX_INSTANCES; i++) {
        if (g_inst[i].used && g_inst[i].node == node) g_inst[i].used = false;
    }
}

static Instance* inst_for_node(int node) {
    for (int i = 0; i < F2D_MAX_INSTANCES; i++) {
        if (g_inst[i].used && g_inst[i].node == node) return &g_inst[i];
    }
    return NULL;
}

void f2d_script_update(Scene* s, float dt) {
    g_time += dt;
    Parser ps;
    memset(&ps, 0, sizeof(ps));
    for (int i = 0; i < F2D_MAX_INSTANCES; i++) {
        Instance* in = &g_inst[i];
        if (!in->used) continue;
        if (in->node < 0 || in->node >= F2D_MAX_NODES || !s->nodes[in->node].alive) {
            in->used = false;
            continue;
        }
        Program* p = &g_programs[in->prog];
        if (!p->used) continue;
        int ctl = 0;
        if (!in->started) {
            exec_block(&ps, p->body, s, in, dt, &ctl);
            ctl = 0;
            if (p->on_start) exec_block(&ps, p->on_start->k[0], s, in, dt, &ctl);
            in->started = true;
        }
        ctl = 0;
        if (p->on_update) {
            Var* v = var_ensure(in, p->param_update);
            if (v) v->v = vnum(dt);
            exec_block(&ps, p->on_update->k[0], s, in, dt, &ctl);
        }
    }
}

void f2d_script_event(Scene* s, int node, int evt, const char* arg, float a, float b) {
    Instance* in = inst_for_node(node);
    if (!in || !in->used) return;
    Program* p = &g_programs[in->prog];
    if (!p->used) return;
    Parser ps;
    memset(&ps, 0, sizeof(ps));
    int ctl = 0;
    if (evt == EVT_COLLIDE && p->on_collide) {
        Var* v = var_ensure(in, p->param_collide);
        if (v) v->v = vstr(arg ? arg : "");
        exec_block(&ps, p->on_collide->k[0], s, in, 0.016f, &ctl);
    } else if (evt == EVT_TOUCH && p->on_touch) {
        Var* vx = var_ensure(in, p->param_touch_x);
        Var* vy = var_ensure(in, p->param_touch_y);
        if (vx) vx->v = vnum(a);
        if (vy) vy->v = vnum(b);
        exec_block(&ps, p->on_touch->k[0], s, in, 0.016f, &ctl);
    }
}