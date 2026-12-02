.class final Lcom/jmgo/setting/recovery/AutoRestore$Set;
.super Ljava/lang/Object;
.source "AutoRestore.java"

# interfaces
.implements Ljava/lang/Runnable;


# instance fields
.field final v:I


# direct methods
.method constructor <init>(I)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput p1, p0, Lcom/jmgo/setting/recovery/AutoRestore$Set;->v:I

    return-void
.end method


# virtual methods
.method public run()V
    .locals 1

    iget v0, p0, Lcom/jmgo/setting/recovery/AutoRestore$Set;->v:I

    invoke-static {v0}, Lcom/jmgo/setting/recovery/AutoRestore;->applyUser(I)V

    return-void
.end method
