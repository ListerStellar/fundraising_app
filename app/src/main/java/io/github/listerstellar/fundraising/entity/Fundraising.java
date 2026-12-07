package io.github.listerstellar.fundraising.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.proxy.HibernateProxy;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Fundraising {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 256)
    private String name;

    @Column(nullable = false)
    private BigDecimal goal;

    @Column(length = 10000)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY,  optional = false)
    @JoinColumn(nullable = false)
    private Customer creator;

    @ManyToMany(mappedBy = "favouriteFundraisings", fetch = FetchType.LAZY)
    @Builder.Default
    private Set<Customer> favouredByCustomers = new HashSet<>();

    @OneToMany(mappedBy = "fundraising", cascade = CascadeType.REMOVE, orphanRemoval = true)
    @Builder.Default
    private Set<Donation> donations = new HashSet<>();

    @PreRemove
    private void removeFromFavourites() {
        // Customer owns the M:N join table, so unlink from the owning side before deletion
        // to prevent PostgreSQL FK constraint violations; iterate over a copy to avoid ConcurrentModificationException.
        for (Customer customer : new HashSet<>(favouredByCustomers)) {
            customer.getFavouriteFundraisings().remove(this);
        }
        favouredByCustomers.clear();
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (o == null) return false;
        Class<?> oEffectiveClass = o instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : o.getClass();
        Class<?> thisEffectiveClass = this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : this.getClass();
        if (thisEffectiveClass != oEffectiveClass) return false;
        Fundraising that = (Fundraising) o;
        return getId() != null && Objects.equals(getId(), that.getId());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Fundraising{" +
                "id=" + id +
                ", name='" + name + '\'' +
                ", goal=" + goal +
                '}';
    }
}
