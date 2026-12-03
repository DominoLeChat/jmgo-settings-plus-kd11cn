.class public final Lcom/jmgo/setting/recovery/NavOrderBridge;
.super Ljava/lang/Object;
.source "NavOrderBridge.java"


# direct methods
.method public static insert(Lcom/jmgo/setting/LifecycleDialog;Ljava/util/List;)V
    .locals 0

    invoke-static {p1}, Lcom/jmgo/setting/recovery/NavOrderBridge;->promoteGeneral(Ljava/util/List;)V

    return-void
.end method

.method public static promoteGeneral(Ljava/util/List;)V
    .locals 5

    if-eqz p0, :cond_0

    invoke-interface {p0}, Ljava/util/List;->size()I

    move-result v0

    const/4 v1, 0x0

    :goto_0
    if-ge v1, v0, :cond_0

    invoke-interface {p0, v1}, Ljava/util/List;->get(I)Ljava/lang/Object;

    move-result-object v2

    check-cast v2, Lcom/jmgo/setting/ModuleBean;

    invoke-virtual {v2}, Lcom/jmgo/setting/ModuleBean;->getModuleView()Lcom/jmgo/setting/module/ModuleView;

    move-result-object v3

    instance-of v3, v3, Lcom/jmgo/setting/module/general/GeneralPage;

    if-eqz v3, :cond_1

    if-eqz v1, :cond_0

    invoke-interface {p0, v1}, Ljava/util/List;->remove(I)Ljava/lang/Object;

    move-result-object v4

    const/4 v3, 0x0

    invoke-interface {p0, v3, v4}, Ljava/util/List;->add(ILjava/lang/Object;)V

    :cond_0
    return-void

    :cond_1
    add-int/lit8 v1, v1, 0x1

    goto :goto_0
.end method
