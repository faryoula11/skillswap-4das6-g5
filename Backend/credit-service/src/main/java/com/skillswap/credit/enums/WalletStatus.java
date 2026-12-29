package com.skillswap.credit.enums;

public enum WalletStatus {
    ACTIVE,   // utilisable
    FROZEN,   // gelé par un administrateur : ne peut ni dépenser ni recevoir
    CLOSED    // clôturé par un administrateur
}
