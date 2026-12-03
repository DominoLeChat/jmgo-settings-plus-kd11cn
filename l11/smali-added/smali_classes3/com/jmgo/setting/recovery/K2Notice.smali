.class public final Lcom/jmgo/setting/recovery/K2Notice;
.super Ljava/lang/Object;
.source "K2Notice.java"

# K2: small main-thread toast helper used by the mutual-exclusion guards.

# interfaces
.implements Ljava/lang/Runnable;


# instance fields
.field private final msg:Ljava/lang/String;


# direct methods
.method private constructor <init>(Ljava/lang/String;)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput-object p1, p0, Lcom/jmgo/setting/recovery/K2Notice;->msg:Ljava/lang/String;

    return-void
.end method

.method public static show(Ljava/lang/String;)V
    .locals 4

    :try_start_0
    new-instance v0, Lcom/jmgo/setting/recovery/K2Notice;

    invoke-direct {v0, p0}, Lcom/jmgo/setting/recovery/K2Notice;-><init>(Ljava/lang/String;)V

    new-instance v1, Landroid/os/Handler;

    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;

    move-result-object v2

    invoke-direct {v1, v2}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V

    invoke-virtual {v1, v0}, Landroid/os/Handler;->post(Ljava/lang/Runnable;)Z
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    return-void

    :catchall_0
    move-exception v0

    return-void
.end method


# virtual methods
.method public run()V
    .locals 3

    :try_start_0
    sget-object v0, Lcom/jmgo/setting/App;->Companion:Lcom/jmgo/setting/App$Companion;

    invoke-virtual {v0}, Lcom/jmgo/setting/App$Companion;->getContext()Landroid/app/Application;

    move-result-object v0

    iget-object v1, p0, Lcom/jmgo/setting/recovery/K2Notice;->msg:Ljava/lang/String;

    const/4 v2, 0x1

    invoke-static {v0, v1, v2}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;

    move-result-object v0

    invoke-virtual {v0}, Landroid/widget/Toast;->show()V
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    return-void

    :catchall_0
    move-exception v0

    return-void
.end method
