package org.thoughtcrime.securesms.pro.subscription

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaySubscriptionModule {

    @Binds
    @IntoSet
    // Grouplair sells nothing in the app: no Play Billing, so no "In-app purchases" label on Google Play
    abstract fun provideNoOpManager(manager: NoOpSubscriptionManager): SubscriptionManager

}