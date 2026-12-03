.class final Lcom/jmgo/setting/recovery/MemcSpeedItem$Obs;
.super Ljava/lang/Object;
.source "MemcSpeedItem.java"

# interfaces
.implements Landroidx/lifecycle/Observer;

.field private final ctx:Landroid/content/Context;

.method constructor <init>(Landroid/content/Context;)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput-object p1, p0, Lcom/jmgo/setting/recovery/MemcSpeedItem$Obs;->ctx:Landroid/content/Context;

    return-void
.end method

.method public onChanged(Ljava/lang/Object;)V
    .locals 1

    :try_start_0
    iget-object v0, p0, Lcom/jmgo/setting/recovery/MemcSpeedItem$Obs;->ctx:Landroid/content/Context;

    invoke-static {v0}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->status(Landroid/content/Context;)V
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    return-void

    :catchall_0
    move-exception v0

    return-void
.end method
