import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { RatingCard } from '../../features/reviews/rating-card';

@Component({
  selector: 'app-home',
  imports: [RouterLink, RatingCard],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  readonly auth = inject(AuthService);
}
