use v5.36;
use JSON::PP;
use List::Util qw(max min);

my ($out, @archives) = @ARGV;
my %seen;
open my $list, '>', "$out/list" or die "$out/list: $!";
for my $archive (@archives) {
    open my $tar, '-|', 'tar', '-xOf', $archive, 'package/icons.json' or die "tar: $!";
    my $data = decode_json(do { local $/; <$tar> });
    close $tar or die "tar failed on $archive";
    my $icons = $data->{icons};
    for my $name (sort keys %$icons) {
        next if $icons->{"$name-icon"};
        my $slug = $name =~ s/-icon\z//r;
        next if $seen{$slug} || $slug !~ /\A[a-z0-9-]+\z/;
        my $icon = $icons->{$name};
        my ($w, $h) = map { $icon->{$_} // $data->{$_} // 16 } qw(width height);
        next if max($w, $h) > 4 * min($w, $h);
        $seen{$slug} = 1;
        my $box = join ' ', $icon->{left} // 0, $icon->{top} // 0, $w, $h;
        open my $svg, '>:utf8', "$out/$slug.svg" or die "$out/$slug.svg: $!";
        print $svg '<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" ',
            qq(width="$w" height="$h" viewBox="$box">$icon->{body}</svg>);
        close $svg or die "$out/$slug.svg: $!";
        say $list $w >= $h ? '-w' : '-h', " $out/$slug.svg";
    }
}
close $list or die "$out/list: $!";
