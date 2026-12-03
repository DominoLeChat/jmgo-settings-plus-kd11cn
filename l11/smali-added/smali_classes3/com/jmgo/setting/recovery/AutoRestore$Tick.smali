.class final Lcom/jmgo/setting/recovery/AutoRestore$Tick;
.super Ljava/lang/Object;
.source "AutoRestore.java"

# interfaces
.implements Ljava/lang/Runnable;


# direct methods
.method constructor <init>()V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method


# virtual methods
.method public run()V
    .locals 0

    invoke-static {}, Lcom/jmgo/setting/recovery/AutoRestore;->tick()V

    return-void
.end method
