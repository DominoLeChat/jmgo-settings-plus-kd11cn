.class final Lcom/jmgo/setting/module/system/SystemPage$MqttOpen;
.super Ljava/lang/Object;
.source "SystemPage.kt"

# interfaces
.implements Lkotlin/jvm/functions/Function1;


# instance fields
.field private final page:Lcom/jmgo/setting/module/system/SystemPage;


# direct methods
.method constructor <init>(Lcom/jmgo/setting/module/system/SystemPage;)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput-object p1, p0, Lcom/jmgo/setting/module/system/SystemPage$MqttOpen;->page:Lcom/jmgo/setting/module/system/SystemPage;

    return-void
.end method


# virtual methods
.method public invoke(Ljava/lang/Object;)Ljava/lang/Object;
    .locals 6

    check-cast p1, Landroid/widget/RelativeLayout;

    const v0, 0x7f0a093e

    invoke-virtual {p1, v0}, Landroid/widget/RelativeLayout;->setId(I)V

    iget-object v0, p0, Lcom/jmgo/setting/module/system/SystemPage$MqttOpen;->page:Lcom/jmgo/setting/module/system/SystemPage;

    invoke-virtual {v0}, Lcom/jmgo/setting/module/ModuleView;->getOperator()Lcom/jmgo/setting/vm/MainLiveData;

    move-result-object v0

    invoke-virtual {v0}, Lcom/jmgo/setting/vm/MainLiveData;->getData()Lcom/jmgo/setting/vm/MainData;

    move-result-object v0

    invoke-virtual {p1}, Landroid/widget/RelativeLayout;->getId()I

    move-result v1

    invoke-virtual {v0, v1}, Lcom/jmgo/setting/vm/MainData;->setMModuleItemId(I)V

    iget-object v0, p0, Lcom/jmgo/setting/module/system/SystemPage$MqttOpen;->page:Lcom/jmgo/setting/module/system/SystemPage;

    invoke-virtual {v0}, Lcom/jmgo/setting/module/ModuleView;->getOperator()Lcom/jmgo/setting/vm/MainLiveData;

    move-result-object v1

    new-instance v2, Lcom/jmgo/setting/recovery/MqttCfg;

    invoke-virtual {v0}, Lcom/jmgo/setting/module/ModuleView;->getMContext()Landroid/content/Context;

    move-result-object v3

    invoke-direct {v2, v3}, Lcom/jmgo/setting/recovery/MqttCfg;-><init>(Landroid/content/Context;)V

    const/4 v3, 0x0

    const/4 v4, 0x2

    const/4 v5, 0x0

    invoke-static {v1, v2, v3, v4, v5}, Lcom/jmgo/setting/vm/MainLiveData;->setOperation$default(Lcom/jmgo/setting/vm/MainLiveData;Lcom/jmgo/setting/module/ModuleView;ZILjava/lang/Object;)V

    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;

    return-object v0
.end method


# Adds the "MQTT" row at the end of the System page.
.method static addTo(Lcom/jmgo/setting/module/system/SystemPage;Landroid/view/View;)V
    .locals 10

    check-cast p1, Landroid/widget/LinearLayout;

    new-instance v0, Lcom/jmgo/setting/widget/ConfigItem;

    invoke-virtual {p0}, Lcom/jmgo/setting/module/ModuleView;->getMContext()Landroid/content/Context;

    move-result-object v2

    const/4 v3, 0x0

    const/4 v4, 0x0

    const/4 v5, 0x6

    const/4 v6, 0x0

    move-object v1, v0

    invoke-direct/range {v1 .. v6}, Lcom/jmgo/setting/widget/ConfigItem;-><init>(Landroid/content/Context;Landroid/util/AttributeSet;IILkotlin/jvm/internal/DefaultConstructorMarker;)V

    new-instance v5, Lcom/jmgo/setting/module/system/SystemPage$MqttOpen;

    invoke-direct {v5, p0}, Lcom/jmgo/setting/module/system/SystemPage$MqttOpen;-><init>(Lcom/jmgo/setting/module/system/SystemPage;)V

    const-string v2, "button"

    const-string v3, "MQTT"

    const/4 v4, 0x0

    const/4 v6, 0x4

    const/4 v7, 0x0

    move-object v1, v0

    invoke-static/range {v1 .. v7}, Lcom/jmgo/setting/widget/ConfigItem;->buildButton$default(Lcom/jmgo/setting/widget/ConfigItem;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lkotlin/jvm/functions/Function1;ILjava/lang/Object;)Lcom/jmgo/setting/widget/ConfigItem;

    move-result-object v0

    invoke-static {p1, v0}, Lcom/jmgo/setting/utils/ViewExtKt;->addConfigItem(Landroid/widget/LinearLayout;Lcom/jmgo/setting/widget/ConfigItem;)V

    return-void
.end method
